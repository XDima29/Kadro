package com.kadro.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kadro.model.AudioTrackOption
import com.kadro.model.DownloadState
import com.kadro.model.QualityOption
import com.kadro.model.VideoMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

data class PendingDownloadTask(
    val processId: String,
    val metadata: VideoMetadata,
    val quality: QualityOption,
    val audioTrack: AudioTrackOption?,
    val splitByChapters: Boolean,
    val selectedChapterIndices: Set<Int>,
)

object DownloadCoordinator {

    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    private val currentTask = AtomicReference<PendingDownloadTask?>(null)

    fun isBusy(): Boolean {
        return when (_state.value) {
            is DownloadState.Starting,
            is DownloadState.Downloading,
            is DownloadState.Merging,
            is DownloadState.SplittingChapters,
            is DownloadState.Saving -> true
            else -> false
        }
    }

    fun startDownload(
        context: Context,
        metadata: VideoMetadata,
        quality: QualityOption,
        audioTrack: AudioTrackOption?,
        splitByChapters: Boolean,
        selectedChapterIndices: Set<Int>,
    ) {
        if (isBusy()) return
        val processId = "kadro_${System.currentTimeMillis()}"
        val task = PendingDownloadTask(
            processId = processId,
            metadata = metadata,
            quality = quality,
            audioTrack = audioTrack,
            splitByChapters = splitByChapters && metadata.chapters.isNotEmpty(),
            selectedChapterIndices = selectedChapterIndices,
        )
        currentTask.set(task)
        _state.value = DownloadState.Starting(metadata.title, quality.label)

        val intent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun cancelDownload(context: Context) {
        val intent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_CANCEL
        }
        context.startService(intent)
    }

    fun dismissFinalState() {
        when (_state.value) {
            is DownloadState.Completed,
            is DownloadState.Failed,
            is DownloadState.Cancelled -> _state.value = DownloadState.Idle
            else -> Unit
        }
    }

    internal fun consumePendingTask(): PendingDownloadTask? = currentTask.get()

    internal fun clearTask() {
        currentTask.set(null)
    }

    internal fun updateState(newState: DownloadState) {
        _state.value = newState
    }
}
