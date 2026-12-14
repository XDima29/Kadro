package com.saverapp.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.saverapp.model.DownloadState
import com.saverapp.model.QualityOption
import com.saverapp.model.VideoMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

data class PendingDownloadTask(
    val processId: String,
    val metadata: VideoMetadata,
    val quality: QualityOption,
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
            is DownloadState.Saving -> true
            else -> false
        }
    }

    fun startDownload(context: Context, metadata: VideoMetadata, quality: QualityOption) {
        if (isBusy()) return
        val processId = "saver_${System.currentTimeMillis()}"
        val task = PendingDownloadTask(
            processId = processId,
            metadata = metadata,
            quality = quality,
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
