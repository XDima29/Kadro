package com.saverapp.model

data class VideoMetadata(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val videoQualities: List<QualityOption>,
    val audioQualities: List<QualityOption>,
)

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
    data class Saving(val title: String) : DownloadState
    data class Completed(val record: DownloadRecord) : DownloadState
    data class Failed(val message: String) : DownloadState
    data object Cancelled : DownloadState
}
