package com.kadro.engine

import com.kadro.model.AudioTrackOption
import com.kadro.model.QualityOption
import com.kadro.model.VideoChapter
import com.kadro.model.VideoMetadata
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

sealed interface DownloadOutput {
    data class SingleFile(val file: File) : DownloadOutput
    data class ChapterFiles(val files: List<File>) : DownloadOutput
}

object YouTubeEngine {

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val chapterPrefixRegex = Regex("""^(\d{1,3})\s*-\s*""")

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

        val audioTracks = buildAudioTracks(parsedFormats, duration)
        val defaultAudioTrack = audioTracks.firstOrNull { it.isDefault } ?: audioTracks.firstOrNull()
        val videoQualities = buildVideoQualities(parsedFormats, defaultAudioTrack)
        val audioQualities = defaultAudioTrack?.trackFormats?.takeIf { it.isNotEmpty() }
            ?: buildAudioQualities(parsedFormats, duration)
        val chapters = parseChapters(root.optJSONArray("chapters"))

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
            audioTracks = audioTracks,
            chapters = chapters,
        )
    }

    fun resolveFormatSelector(
        quality: QualityOption,
        audioTrack: AudioTrackOption?,
    ): String {
        if (quality.isAudioOnly) {
            return if (audioTrack != null && quality.extractAudioFormat == "mp3") {
                "${audioTrack.preferredFormatId}/bestaudio/best"
            } else {
                quality.formatSelector
            }
        }

        val videoId = quality.videoFormatId ?: return quality.formatSelector
        if (audioTrack == null) return quality.formatSelector

        if (quality.hasEmbeddedAudio && audioTrack.isDefault) {
            return videoId
        }

        val chosenVideoId = if (quality.hasEmbeddedAudio && !quality.videoOnlyFormatId.isNullOrBlank()) {
            quality.videoOnlyFormatId
        } else {
            videoId
        }
        return "$chosenVideoId+${audioTrack.preferredFormatId}/$chosenVideoId+bestaudio/best"
    }

    fun estimateSizeBytes(
        quality: QualityOption,
        audioTrack: AudioTrackOption?,
    ): Long? {
        if (quality.isAudioOnly || audioTrack == null) return quality.estimatedSizeBytes
        if (quality.hasEmbeddedAudio && audioTrack.isDefault) return quality.estimatedSizeBytes
        val vSize = quality.videoSizeBytes ?: return quality.estimatedSizeBytes
        val aSize = audioTrack.estimatedSizeBytes
        return if (aSize != null) vSize + aSize else vSize
    }

    fun codecSummaryWithAudio(
        quality: QualityOption,
        audioTrack: AudioTrackOption?,
    ): String {
        if (quality.isAudioOnly || audioTrack == null || quality.videoCodecName.isBlank()) {
            return quality.codecInfo
        }
        val fpsText = if (quality.fps > 0) " • ${quality.fps} fps" else ""
        return "MP4 • ${quality.videoCodecName} + ${audioTrack.codecName}$fpsText"
    }

    fun download(
        url: String,
        quality: QualityOption,
        audioTrack: AudioTrackOption?,
        splitByChapters: Boolean,
        selectedChapterIndices: Set<Int>,
        workDir: File,
        processId: String,
        onProgress: (progress: Float, etaSeconds: Long, line: String, isMerging: Boolean, isSplitting: Boolean) -> Unit,
    ): DownloadOutput {
        if (!workDir.exists()) workDir.mkdirs()
        workDir.listFiles()?.forEach { it.deleteRecursively() }

        val chaptersDir = File(workDir, "chapters")
        if (splitByChapters) chaptersDir.mkdirs()

        val formatSelector = resolveFormatSelector(quality, audioTrack)
        val outputTemplate = File(workDir, "media_output.%(ext)s").absolutePath

        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--no-check-certificates")
            addOption("-f", formatSelector)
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

            if (splitByChapters) {
                addOption("--split-chapters")
                val chapterTemplate = File(
                    chaptersDir,
                    "%(section_number)02d - %(section_title).80s.%(ext)s",
                ).absolutePath
                addOption("-o", "chapter:$chapterTemplate")
            }
        }

        YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
            val lower = line.lowercase()
            val isSplitting = lower.contains("[splitchapters]") ||
                lower.contains("splitting video by chapters") ||
                lower.contains("splitting by chapters")
            val isMerging = !isSplitting && (
                lower.contains("[merger]") ||
                    lower.contains("merging formats") ||
                    lower.contains("[extractaudio]") ||
                    (lower.contains("destination:") && lower.endsWith(".mp3"))
                )
            onProgress(progress, etaInSeconds, line, isMerging, isSplitting)
        }

        if (splitByChapters) {
            val allChapters = chaptersDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.sortedBy { extractChapterNumber(it.name) ?: Int.MAX_VALUE }
                .orEmpty()

            val filteredChapters = if (selectedChapterIndices.isNotEmpty()) {
                allChapters.filter { file ->
                    val num = extractChapterNumber(file.name)
                    num == null || num in selectedChapterIndices
                }
            } else {
                allChapters
            }

            if (filteredChapters.isNotEmpty()) {
                return DownloadOutput.ChapterFiles(filteredChapters)
            }
        }

        val producedFiles = workDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.sortedByDescending { it.length() }
            .orEmpty()

        val mainFile = producedFiles.firstOrNull()
            ?: throw IllegalStateException("Файл после загрузки не найден.")

        return DownloadOutput.SingleFile(mainFile)
    }

    fun cancel(processId: String) {
        YoutubeDL.getInstance().destroyProcessById(processId)
    }

    private fun extractChapterNumber(fileName: String): Int? {
        return chapterPrefixRegex.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun parseChapters(array: JSONArray?): List<VideoChapter> {
        if (array == null || array.length() == 0) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val start = obj.optDouble("start_time", -1.0)
                val end = obj.optDouble("end_time", -1.0)
                if (start < 0.0 || end <= start) continue
                val title = obj.optString("title").trim().ifBlank { "Клип ${i + 1}" }
                add(
                    VideoChapter(
                        index = i + 1,
                        title = title,
                        startTimeSeconds = start.toLong(),
                        endTimeSeconds = end.toLong(),
                    )
                )
            }
        }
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
        val language: String,
        val formatNote: String,
        val languagePreference: Int,
    ) {
        val hasVideo: Boolean get() = vcodec != "none" && vcodec.isNotBlank() && height > 0
        val hasAudio: Boolean get() = acodec != "none" && acodec.isNotBlank()
        val isHdr: Boolean get() = dynamicRange.isNotBlank() && !dynamicRange.equals("SDR", ignoreCase = true)
        val isDrc: Boolean get() = formatId.endsWith("-drc", ignoreCase = true) ||
            formatNote.contains("drc", ignoreCase = true)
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
            val rawLang = obj.optString("language", "").trim()
            val language = if (rawLang.equals("null", ignoreCase = true) || rawLang.equals("none", ignoreCase = true)) {
                ""
            } else {
                rawLang
            }
            val formatNote = obj.optString("format_note", "").trim()
            val languagePreference = obj.optInt("language_preference", -1)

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
                    language = language,
                    formatNote = formatNote,
                    languagePreference = languagePreference,
                )
            )
        }
        return result
    }

    private fun buildAudioTracks(
        formats: List<RawFormat>,
        durationSeconds: Long,
    ): List<AudioTrackOption> {
        val audioOnly = formats.filter { !it.hasVideo && it.hasAudio }
        if (audioOnly.isEmpty()) return emptyList()

        data class TrackKey(
            val langNormalized: String,
            val isDubbed: Boolean,
        )

        val grouped = audioOnly.groupBy { f ->
            val lang = f.language.lowercase().substringBefore('-').ifBlank { "default" }
            val noteLower = f.formatNote.lowercase()
            val isDubbed = noteLower.contains("dub") || noteLower.contains("дубл") || noteLower.contains("auto-dub")
            TrackKey(langNormalized = lang, isDubbed = isDubbed)
        }

        val tracks = grouped.entries.mapNotNull { (key, streams) ->
            val nonDrc = streams.filterNot { it.isDrc }.ifEmpty { streams }
            val bestM4a = nonDrc
                .filter { it.ext == "m4a" || it.acodec.startsWith("mp4a", ignoreCase = true) }
                .maxByOrNull { it.abr.takeIf { b -> b > 0 } ?: it.tbr }
            val bestAny = nonDrc.maxByOrNull { it.abr.takeIf { b -> b > 0 } ?: it.tbr }
            val preferred = bestM4a ?: bestAny ?: return@mapNotNull null

            val isOriginal = streams.any {
                it.formatNote.contains("original", ignoreCase = true) ||
                    it.formatNote.contains("оригинал", ignoreCase = true) ||
                    it.languagePreference >= 1
            }
            val rawCode = streams.firstOrNull { it.language.isNotBlank() }?.language
            val langLabel = formatLanguageLabel(rawCode)
            val badge = when {
                isOriginal -> "Оригинал"
                key.isDubbed -> "Дубляж"
                else -> null
            }
            val displayLabel = when {
                langLabel == null -> "Основная дорожка"
                badge != null -> "$langLabel ($badge)"
                else -> langLabel
            }

            val bitrate = (preferred.abr.takeIf { it > 0 } ?: preferred.tbr).roundToInt()
            val trackAudioQualities = buildAudioQualities(nonDrc, durationSeconds)

            AudioTrackOption(
                id = "track_${key.langNormalized}_${key.isDubbed}_${preferred.formatId}",
                languageCode = rawCode,
                label = displayLabel,
                badge = badge,
                preferredFormatId = preferred.formatId,
                codecName = prettyAudioCodec(preferred.acodec),
                bitrateKbps = bitrate,
                estimatedSizeBytes = preferred.filesize,
                isDefault = false,
                trackFormats = trackAudioQualities,
            )
        }

        val sorted = tracks.sortedWith(
            compareByDescending<AudioTrackOption> { it.badge == "Оригинал" }
                .thenByDescending { it.languageCode?.startsWith("ru", ignoreCase = true) == true }
                .thenByDescending { it.languageCode?.startsWith("en", ignoreCase = true) == true }
                .thenBy { it.label }
        )

        return sorted.mapIndexed { index, track ->
            track.copy(isDefault = index == 0)
        }
    }

    private fun formatLanguageLabel(code: String?): String? {
        val clean = code?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("default", ignoreCase = true) || clean.equals("und", ignoreCase = true)) {
            return null
        }
        val locale = Locale.forLanguageTag(clean)
        val ruName = locale.getDisplayLanguage(Locale.forLanguageTag("ru")).trim()
        if (ruName.isEmpty() || ruName.equals(clean, ignoreCase = true)) {
            return clean.uppercase()
        }
        return ruName.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.forLanguageTag("ru")) else ch.toString()
        }
    }

    private fun buildVideoQualities(
        formats: List<RawFormat>,
        defaultAudioTrack: AudioTrackOption?,
    ): List<QualityOption> {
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
                    { codecPriority(it.vcodec, key.height) },
                    { if (it.hasAudio) 1 else 0 },
                    { if (it.protocol.startsWith("http")) 1 else 0 },
                    { it.tbr },
                )
            ) ?: return@mapNotNull null

            val bestVideoOnly = candidates
                .filter { !it.hasAudio }
                .maxWithOrNull(
                    compareBy<RawFormat>(
                        { codecPriority(it.vcodec, key.height) },
                        { if (it.protocol.startsWith("http")) 1 else 0 },
                        { it.tbr },
                    )
                )

            val needsAudioMerge = !chosen.hasAudio
            val audioForMerge = if (needsAudioMerge) defaultAudioTrack else null
            val formatSelector = when {
                !needsAudioMerge -> chosen.formatId
                audioForMerge != null -> "${chosen.formatId}+${audioForMerge.preferredFormatId}/${chosen.formatId}+bestaudio/best"
                else -> "${chosen.formatId}+bestaudio/best"
            }

            val totalSize = when {
                chosen.filesize != null && audioForMerge?.estimatedSizeBytes != null ->
                    chosen.filesize + audioForMerge.estimatedSizeBytes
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
                audioForMerge != null -> audioForMerge.codecName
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
                videoFormatId = chosen.formatId,
                videoOnlyFormatId = bestVideoOnly?.formatId,
                hasEmbeddedAudio = chosen.hasAudio,
                videoSizeBytes = chosen.filesize,
                videoCodecName = videoCodecName,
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
                    id = "audio_mp3_192_${bestAudio.formatId}",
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
