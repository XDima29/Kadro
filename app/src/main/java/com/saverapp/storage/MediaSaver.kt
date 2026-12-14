package com.saverapp.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SavedMediaResult(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
)

object MediaSaver {

    fun saveToDownloads(
        context: Context,
        sourceFile: File,
        videoTitle: String,
        qualityTag: String,
        isAudioOnly: Boolean,
    ): SavedMediaResult {
        val extension = sourceFile.extension.lowercase().ifBlank {
            if (isAudioOnly) "m4a" else "mp4"
        }
        val mimeType = resolveMimeType(extension, isAudioOnly)
        val safeTitle = sanitizeFileName(videoTitle).take(80).ifBlank { "youtube_media" }
        val safeTag = sanitizeFileName(qualityTag).take(24)
        val baseName = if (safeTag.isNotBlank()) "${safeTitle}_$safeTag" else safeTitle
        val fileName = "$baseName.$extension"
        val fileSize = sourceFile.length()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, sourceFile, fileName, mimeType, fileSize)
        } else {
            saveLegacy(context, sourceFile, baseName, extension, mimeType, fileSize)
        }
    }

    private fun saveWithMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        fileSize: Long,
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SaverApp")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Не удалось создать файл в папке Загрузки.")

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Не удалось открыть поток записи для сохранения файла.")

            val finalizeValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, finalizeValues, null, null)
        } catch (t: Throwable) {
            resolver.delete(itemUri, null, null)
            throw t
        }

        return SavedMediaResult(
            uri = itemUri,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSize,
        )
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(
        context: Context,
        sourceFile: File,
        baseName: String,
        extension: String,
        mimeType: String,
        fileSize: Long,
    ): SavedMediaResult {
        val downloadsDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SaverApp"
        )
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        var target = File(downloadsDir, "$baseName.$extension")
        var counter = 1
        while (target.exists()) {
            target = File(downloadsDir, "${baseName}_$counter.$extension")
            counter++
        }

        FileInputStream(sourceFile).use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null
        )

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            target
        )

        return SavedMediaResult(
            uri = uri,
            fileName = target.name,
            mimeType = mimeType,
            fileSizeBytes = fileSize,
        )
    }

    private fun resolveMimeType(extension: String, isAudioOnly: Boolean): String {
        val fromSystem = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        if (!fromSystem.isNullOrBlank()) return fromSystem
        return when (extension) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> if (isAudioOnly) "audio/webm" else "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            else -> if (isAudioOnly) "audio/*" else "video/*"
        }
    }

    private fun sanitizeFileName(input: String): String {
        return input
            .replace(Regex("""[\\/:*?"<>|\n\r\t]+"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }
}
