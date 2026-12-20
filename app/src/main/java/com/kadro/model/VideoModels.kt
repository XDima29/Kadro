package com.kadro.model

data class VideoMetadata(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val videoQualities: List<QualityOption>,
    val audioQualities: List<QualityOption>,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val chapters: List<VideoChapter> = emptyList(),
)

data class AudioTrackOption(
    val id: String,
    val languageCode: String?,
    val label: String,
    val badge: String?,
    val preferredFormatId: String,
    val codecName: String,
    val bitrateKbps: Int,
    val estimatedSizeBytes: Long?,
    val isDefault: Boolean,
    val trackFormats: List<QualityOption> = emptyList(),
)

data class VideoChapter(
    val index: Int, // 1-based section number matching yt-dlp %(section_number)
    val title: String,
    val startTimeSeconds: Long,
    val endTimeSeconds: Long,
) {
    val durationSeconds: Long
        get() = (endTimeSeconds - startTimeSeconds).coerceAtLeast(0L)
}

data class QualityOption(
    val id: String,
    val label: String,
    val badge: String?,
    val codecInfo: String,
    val estimatedSizeBytes: Long?,
    val height: Int,
    val fps: Int,
    val isAudioOnly: Boolean,
    val formatSelector: String,
    val mergeToMp4: Boolean,
    val extractAudioFormat: String? = null,
    val outputExtension: String = "mp4",
    val videoFormatId: String? = null,
    val videoOnlyFormatId: String? = null,
    val hasEmbeddedAudio: Boolean = false,
    val videoSizeBytes: Long? = null,
    val videoCodecName: String = "",
)

data class DownloadRecord(
    val id: String,
    val title: String,
    val uploader: String,
    val qualityLabel: String,
    val fileName: String,
    val contentUri: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val timestampMillis: Long,
    val isAudioOnly: Boolean,
    val thumbnailUrl: String?,
    val audioTrackLabel: String? = null,
    val chaptersCount: Int = 0,
    val folderPath: String? = null,
)

enum class ThemeMode(val storageKey: String, val displayName: String) {
    SYSTEM("system", "Системная"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная"),
    AMOLED("amoled", "AMOLED"),
    ;

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

enum class AccentPalette(
    val storageKey: String,
    val displayName: String,
    val previewColorHex: Long,
) {
    CRIMSON("crimson", "Киноалый", 0xFFE53935),
    OCEAN("ocean", "Океан", 0xFF1E88E5),
    EMERALD("emerald", "Изумруд", 0xFF10B981),
    AMETHYST("amethyst", "Аметист", 0xFF8B5CF6),
    SUNSET("sunset", "Закат", 0xFFF59E0B),
    MONOCHROME("monochrome", "Монохром", 0xFF52525B),
    ;

    companion object {
        fun fromKey(key: String?): AccentPalette =
            entries.firstOrNull { it.storageKey == key } ?: CRIMSON
    }
}

data class AppAppearance(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.CRIMSON,
    val useDynamicColor: Boolean = false,
)

sealed interface EngineState {
    data object Initializing : EngineState
    data object Ready : EngineState
    data class Error(val message: String) : EngineState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Starting(val title: String, val qualityLabel: String) : DownloadState
    data class Downloading(
        val title: String,
        val qualityLabel: String,
        val progress: Float,
        val etaSeconds: Long,
        val statusText: String,
    ) : DownloadState
    data class Merging(val title: String, val qualityLabel: String) : DownloadState
    data class SplittingChapters(val title: String, val chaptersCount: Int) : DownloadState
    data class Saving(val title: String) : DownloadState
    data class Completed(val record: DownloadRecord) : DownloadState
    data class Failed(val message: String) : DownloadState
    data object Cancelled : DownloadState
}
