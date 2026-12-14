package com.saverapp.engine

import com.saverapp.model.QualityOption
import com.saverapp.model.VideoMetadata
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

object YouTubeEngine {

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

    fun extractUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        return urlRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']')
    }

    fun isSupportedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun fetchMetadata(rawUrl: String): VideoMetadata {
        val request = YoutubeDLRequest(rawUrl).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--skip-download")
            addOption("--no-check-certificates")
        }

        val response = YoutubeDL.getInstance().execute(request)
        val rawOut = response.out.trim()
        val jsonStart = rawOut.indexOf('{')
        if (jsonStart < 0) {
            throw IllegalStateException("Не удалось получить данные о видео. Проверьте ссылку.")
        }
        val root = JSONObject(rawOut.substring(jsonStart))

        val id = root.optString("id", System.currentTimeMillis().toString())
        val webpageUrl = root.optString("webpage_url").ifBlank { rawUrl }
        val title = root.optString("title").ifBlank { "Видео YouTube" }
        val uploader = root.optString("uploader")
            .ifBlank { root.optString("channel") }
            .ifBlank { "YouTube" }
        val duration = root.optDouble("duration", 0.0).toLong().coerceAtLeast(0L)
        val thumbnail = root.optString("thumbnail").takeIf { it.isNotBlank() }

        val formatsArray = root.optJSONArray("formats") ?: JSONArray()
        val parsedFormats = parseRawFormats(formatsArray, duration)

        val videoQualities = buildVideoQualities(parsedFormats)
        val audioQualities = buildAudioQualities(parsedFormats, duration)

        if (videoQualities.isEmpty() && audioQualities.isEmpty()) {
            throw IllegalStateException("Для этого видео не найдено доступных форматов для скачивания.")
        }

        return VideoMetadata(
            id = id,
            url = webpageUrl,
            title = title,
            uploader = uploader,
            durationSeconds = duration,
            thumbnailUrl = thumbnail,
            videoQualities = videoQualities,
            audioQualities = audioQualities,
        )
    }

    fun download(
        url: String,
        quality: QualityOption,
        workDir: File,
        processId: String,
        onProgress: (progress: Float, etaSeconds: Long, line: String, isMerging: Boolean) -> Unit,
    ): File {
        if (!workDir.exists()) workDir.mkdirs()
        workDir.listFiles()?.forEach { it.deleteRecursively() }

        val outputTemplate = File(workDir, "media_output.%(ext)s").absolutePath
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--no-check-certificates")
            addOption("-f", quality.formatSelector)
            addOption("-o", outputTemplate)

            if (quality.isAudioOnly) {
                quality.extractAudioFormat?.let { fmt ->
                    addOption("-x")
                    addOption("--audio-format", fmt)
                    if (fmt == "mp3") {
                        addOption("--audio-quality", "192K")
                    }
                }
            } else if (quality.mergeToMp4) {
                addOption("--merge-output-format", "mp4")
            }
        }

        YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
            val lower = line.lowercase()
            val isMerging = lower.contains("[merger]") ||
                lower.contains("merging formats") ||
                lower.contains("[extractaudio]") ||
                lower.contains("destination:") && lower.endsWith(".mp3")
            onProgress(progress, etaInSeconds, line, isMerging)
        }

        val producedFiles = workDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.sortedByDescending { it.length() }
            .orEmpty()

        return producedFiles.firstOrNull()
            ?: throw IllegalStateException("Файл после загрузки не найден.")
    }

    fun cancel(processId: String) {
        YoutubeDL.getInstance().destroyProcessById(processId)
    }

    private data class RawFormat(
        val formatId: String,
        val ext: String,
        val height: Int,
        val width: Int,
        val fps: Int,
        val vcodec: String,
        val acodec: String,
        val filesize: Long?,
        val abr: Double,
        val tbr: Double,
        val dynamicRange: String,
        val protocol: String,
    ) {
        val hasVideo: Boolean get() = vcodec != "none" && vcodec.isNotBlank() && height > 0
        val hasAudio: Boolean get() = acodec != "none" && acodec.isNotBlank()
        val isHdr: Boolean get() = dynamicRange.isNotBlank() && !dynamicRange.equals("SDR", ignoreCase = true)
    }

    private fun parseRawFormats(array: JSONArray, durationSeconds: Long): List<RawFormat> {
        val result = mutableListOf<RawFormat>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val formatId = obj.optString("format_id").trim()
            if (formatId.isEmpty()) continue

            val ext = obj.optString("ext", "").lowercase()
            val protocol = obj.optString("protocol", "").lowercase()
            if (ext == "mhtml" || protocol == "mhtml") continue

            val vcodec = obj.optString("vcodec", "none").ifBlank { "none" }
            val acodec = obj.optString("acodec", "none").ifBlank { "none" }
            if (vcodec == "none" && acodec == "none") continue

            val height = obj.optInt("height", 0)
            val width = obj.optInt("width", 0)
            val fps = obj.optDouble("fps", 0.0).roundToInt().coerceAtLeast(0)
            val abr = obj.optDouble("abr", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val tbr = obj.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val dynamicRange = obj.optString("dynamic_range", "SDR").ifBlank { "SDR" }

            val exactSize = obj.optLong("filesize", -1L).takeIf { it > 0L }
            val approxSize = obj.optLong("filesize_approx", -1L).takeIf { it > 0L }
            val bitrateEstimate = if (durationSeconds > 0 && tbr > 0) {
                (tbr * 1000.0 / 8.0 * durationSeconds).toLong()
            } else {
                null
            }
            val size = exactSize ?: approxSize ?: bitrateEstimate

            result.add(
                RawFormat(
                    formatId = formatId,
                    ext = ext,
                    height = height,
                    width = width,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = acodec,
                    filesize = size,
                    abr = abr,
                    tbr = tbr,
                    dynamicRange = dynamicRange,
                    protocol = protocol,
                )
            )
        }
        return result
    }

    private fun buildVideoQualities(formats: List<RawFormat>): List<QualityOption> {
        val audioStreams = formats.filter { !it.hasVideo && it.hasAudio }
        val bestM4aAudio = audioStreams
            .filter { it.ext == "m4a" || it.acodec.startsWith("mp4a", ignoreCase = true) }
            .maxByOrNull { it.abr.takeIf { b -> b > 0 } ?: it.tbr }
        val bestAnyAudio = audioStreams
            .maxByOrNull { it.abr.takeIf { b -> b > 0 } ?: it.tbr }
        val preferredAudio = bestM4aAudio ?: bestAnyAudio

        val videoStreams = formats.filter { it.hasVideo }
        if (videoStreams.isEmpty()) return emptyList()

        data class BucketKey(val height: Int, val highFps: Boolean, val isHdr: Boolean)

        val grouped = videoStreams.groupBy { f ->
            BucketKey(
                height = f.height,
                highFps = f.fps >= 48,
                isHdr = f.isHdr,
            )
        }

        val options = grouped.entries.mapNotNull { (key, candidates) ->
            val chosen = candidates.maxWithOrNull(
                compareBy<RawFormat>(
                    // Prefer H.264 (avc1) for universal Android/player compatibility, then VP9, then AV1
                    { codecPriority(it.vcodec, key.height) },
                    // Prefer already-muxed streams if same codec priority
                    { if (it.hasAudio) 1 else 0 },
                    // Prefer https over m3u8_native when both exist
                    { if (it.protocol.startsWith("http")) 1 else 0 },
                    // Prefer higher bitrate
                    { it.tbr },
                )
            ) ?: return@mapNotNull null

            val needsAudioMerge = !chosen.hasAudio
            val audioForMerge = if (needsAudioMerge) preferredAudio else null
            val formatSelector = when {
                !needsAudioMerge -> chosen.formatId
                audioForMerge != null -> "${chosen.formatId}+${audioForMerge.formatId}/${chosen.formatId}+bestaudio/best"
                else -> "${chosen.formatId}+bestaudio/best"
            }

            val totalSize = when {
                chosen.filesize != null && audioForMerge?.filesize != null ->
                    chosen.filesize + audioForMerge.filesize
                else -> chosen.filesize
            }

            val fpsLabel = if (key.highFps && chosen.fps > 0) "${chosen.fps}" else ""
            val hdrSuffix = if (key.isHdr) " HDR" else ""
            val resolutionLabel = "${key.height}p$fpsLabel$hdrSuffix"

            val badge = when {
                key.height >= 2160 -> "4K"
                key.height >= 1440 -> "2K"
                key.height >= 1080 -> "Full HD"
                key.height >= 720 -> "HD"
                else -> "SD"
            }

            val videoCodecName = prettyVideoCodec(chosen.vcodec)
            val audioCodecName = when {
                chosen.hasAudio -> prettyAudioCodec(chosen.acodec)
                audioForMerge != null -> prettyAudioCodec(audioForMerge.acodec)
                else -> "Аудио"
            }
            val fpsText = if (chosen.fps > 0) " • ${chosen.fps} fps" else ""
            val codecInfo = "MP4 • $videoCodecName + $audioCodecName$fpsText"

            QualityOption(
                id = "video_${key.height}_${key.highFps}_${key.isHdr}_${chosen.formatId}",
                label = resolutionLabel,
                badge = badge,
                codecInfo = codecInfo,
                estimatedSizeBytes = totalSize,
                height = key.height,
                fps = chosen.fps,
                isAudioOnly = false,
                formatSelector = formatSelector,
                mergeToMp4 = true,
                outputExtension = "mp4",
            )
        }

        return options.sortedWith(
            compareByDescending<QualityOption> { it.height }
                .thenByDescending { it.fps }
                .thenByDescending { it.label.contains("HDR") }
        )
    }

    private fun buildAudioQualities(formats: List<RawFormat>, durationSeconds: Long): List<QualityOption> {
        val audioStreams = formats
            .filter { !it.hasVideo && it.hasAudio }
            .sortedByDescending { it.abr.takeIf { b -> b > 0 } ?: it.tbr }

        val result = mutableListOf<QualityOption>()

        val bestAudio = audioStreams.firstOrNull()
        if (bestAudio != null) {
            val mp3Estimate = if (durationSeconds > 0) {
                (192_000L / 8L) * durationSeconds
            } else {
                bestAudio.filesize
            }
            result.add(
                QualityOption(
                    id = "audio_mp3_192",
                    label = "MP3 • 192 кбит/с",
                    badge = "MP3",
                    codecInfo = "Универсальный аудиофайл (конвертация FFmpeg)",
                    estimatedSizeBytes = mp3Estimate,
                    height = 0,
                    fps = 0,
                    isAudioOnly = true,
                    formatSelector = "${bestAudio.formatId}/bestaudio/best",
                    mergeToMp4 = false,
                    extractAudioFormat = "mp3",
                    outputExtension = "mp3",
                )
            )
        }

        val seenKeys = mutableSetOf<String>()
        for (stream in audioStreams) {
            val kbps = (stream.abr.takeIf { it > 0 } ?: stream.tbr).roundToInt()
            val codecName = prettyAudioCodec(stream.acodec)
            val extUpper = stream.ext.uppercase().ifBlank { "AUDIO" }
            val dedupKey = "${extUpper}_${kbps / 16}"
            if (!seenKeys.add(dedupKey)) continue

            val bitrateText = if (kbps > 0) "$kbps кбит/с" else "Оригинал"
            result.add(
                QualityOption(
                    id = "audio_${stream.formatId}",
                    label = "$extUpper • $bitrateText",
                    badge = extUpper,
                    codecInfo = "Оригинальная дорожка • $codecName",
                    estimatedSizeBytes = stream.filesize,
                    height = 0,
                    fps = 0,
                    isAudioOnly = true,
                    formatSelector = stream.formatId,
                    mergeToMp4 = false,
                    extractAudioFormat = null,
                    outputExtension = stream.ext.ifBlank { "m4a" },
                )
            )
        }

        return result
    }

    private fun codecPriority(vcodec: String, height: Int): Int {
        val lower = vcodec.lowercase()
        return when {
            lower.startsWith("avc1") || lower.startsWith("h264") -> if (height <= 1080) 4 else 2
            lower.startsWith("vp9") || lower.startsWith("vp09") -> 3
            lower.startsWith("av01") -> 2
            else -> 1
        }
    }

    private fun prettyVideoCodec(vcodec: String): String {
        val lower = vcodec.lowercase()
        return when {
            lower.startsWith("avc1") || lower.startsWith("h264") -> "H.264"
            lower.startsWith("vp9") || lower.startsWith("vp09") -> "VP9"
            lower.startsWith("av01") -> "AV1"
            lower.startsWith("hev1") || lower.startsWith("hvc1") -> "HEVC"
            else -> vcodec.substringBefore('.').uppercase()
        }
    }

    private fun prettyAudioCodec(acodec: String): String {
        val lower = acodec.lowercase()
        return when {
            lower.startsWith("mp4a") -> "AAC"
            lower.startsWith("opus") -> "Opus"
            lower.startsWith("vorbis") -> "Vorbis"
            lower.startsWith("mp3") -> "MP3"
            else -> acodec.substringBefore('.').uppercase()
        }
    }
}
