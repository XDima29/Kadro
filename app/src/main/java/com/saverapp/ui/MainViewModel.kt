package com.saverapp.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.saverapp.SaverApplication
import com.saverapp.download.DownloadCoordinator
import com.saverapp.engine.YouTubeEngine
import com.saverapp.model.DownloadRecord
import com.saverapp.model.DownloadState
import com.saverapp.model.EngineState
import com.saverapp.model.QualityOption
import com.saverapp.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MediaTab {
    VIDEO,
    AUDIO,
}

data class MainUiState(
    val urlInput: String = "",
    val isFetching: Boolean = false,
    val fetchError: String? = null,
    val metadata: VideoMetadata? = null,
    val selectedTab: MediaTab = MediaTab.VIDEO,
    val selectedQualityId: String? = null,
    val isUpdatingEngine: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val activeQualities: List<QualityOption>
        get() = when (selectedTab) {
            MediaTab.VIDEO -> metadata?.videoQualities.orEmpty()
            MediaTab.AUDIO -> metadata?.audioQualities.orEmpty()
        }

    val selectedQuality: QualityOption?
        get() = activeQualities.firstOrNull { it.id == selectedQualityId }
            ?: activeQualities.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val saverApp: SaverApplication = application as SaverApplication

    val engineState: StateFlow<EngineState> = saverApp.engineState
    val downloadState: StateFlow<DownloadState> = DownloadCoordinator.state
    val history: StateFlow<List<DownloadRecord>> = saverApp.historyStore.records

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    fun onUrlChanged(value: String) {
        _uiState.update { it.copy(urlInput = value, fetchError = null) }
    }

    fun clearUrl() {
        fetchJob?.cancel()
        _uiState.update {
            it.copy(
                urlInput = "",
                isFetching = false,
                fetchError = null,
                metadata = null,
                selectedQualityId = null,
            )
        }
    }

    fun onSharedText(rawText: String) {
        val extracted = YouTubeEngine.extractUrl(rawText) ?: rawText.trim()
        if (extracted.isBlank()) return
        _uiState.update { it.copy(urlInput = extracted, fetchError = null) }
        viewModelScope.launch {
            // Wait until yt-dlp finishes unpacking on first launch before fetching
            engineState.first { it is EngineState.Ready }
            fetchFormats()
        }
    }

    fun retryEngineInit() {
        saverApp.initializeEngine()
    }

    fun fetchFormats() {
        val currentEngine = engineState.value
        if (currentEngine !is EngineState.Ready) {
            _uiState.update { it.copy(snackbarMessage = "Дождитесь завершения подготовки движка") }
            return
        }

        val raw = _uiState.value.urlInput
        val url = YouTubeEngine.extractUrl(raw)
        if (url == null || !YouTubeEngine.isSupportedUrl(url)) {
            _uiState.update {
                it.copy(fetchError = "Вставьте корректную ссылку (например, https://youtu.be/...)")
            }
            return
        }

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    urlInput = url,
                    isFetching = true,
                    fetchError = null,
                    metadata = null,
                    selectedQualityId = null,
                )
            }
            try {
                val metadata = withContext(Dispatchers.IO) {
                    YouTubeEngine.fetchMetadata(url)
                }
                val defaultTab = if (metadata.videoQualities.isNotEmpty()) {
                    MediaTab.VIDEO
                } else {
                    MediaTab.AUDIO
                }
                val defaultQuality = pickDefaultQuality(metadata, defaultTab)
                _uiState.update {
                    it.copy(
                        isFetching = false,
                        metadata = metadata,
                        selectedTab = defaultTab,
                        selectedQualityId = defaultQuality?.id,
                    )
                }
            } catch (t: Throwable) {
                val msg = buildFriendlyError(t.message)
                _uiState.update {
                    it.copy(
                        isFetching = false,
                        fetchError = msg,
                    )
                }
            }
        }
    }

    fun selectTab(tab: MediaTab) {
        _uiState.update { state ->
            val list = when (tab) {
                MediaTab.VIDEO -> state.metadata?.videoQualities.orEmpty()
                MediaTab.AUDIO -> state.metadata?.audioQualities.orEmpty()
            }
            val currentStillValid = list.any { it.id == state.selectedQualityId }
            val nextId = if (currentStillValid) {
                state.selectedQualityId
            } else {
                state.metadata?.let { pickDefaultQuality(it, tab)?.id }
            }
            state.copy(selectedTab = tab, selectedQualityId = nextId)
        }
    }

    fun selectQuality(qualityId: String) {
        _uiState.update { it.copy(selectedQualityId = qualityId) }
    }

    fun startDownload(context: Context) {
        val state = _uiState.value
        val metadata = state.metadata ?: return
        val quality = state.selectedQuality ?: return
        if (DownloadCoordinator.isBusy()) {
            _uiState.update { it.copy(snackbarMessage = "Дождитесь завершения текущей загрузки") }
            return
        }
        DownloadCoordinator.startDownload(context.applicationContext, metadata, quality)
    }

    fun cancelDownload(context: Context) {
        DownloadCoordinator.cancelDownload(context.applicationContext)
    }

    fun dismissDownloadBanner() {
        DownloadCoordinator.dismissFinalState()
    }

    fun updateYtDlp() {
        if (_uiState.value.isUpdatingEngine) return
        if (engineState.value !is EngineState.Ready) {
            _uiState.update { it.copy(snackbarMessage = "Движок ещё не готов") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingEngine = true) }
            val message = try {
                saverApp.updateYtDlp()
            } catch (t: Throwable) {
                "Ошибка обновления yt-dlp: ${t.message ?: "проверьте интернет"}"
            }
            _uiState.update { it.copy(isUpdatingEngine = false, snackbarMessage = message) }
        }
    }

    fun removeHistoryItem(id: String) {
        saverApp.historyStore.removeRecord(id)
    }

    fun clearHistory() {
        saverApp.historyStore.clearAll()
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun pickDefaultQuality(metadata: VideoMetadata, tab: MediaTab): QualityOption? {
        return when (tab) {
            MediaTab.VIDEO -> {
                metadata.videoQualities.firstOrNull { it.height == 1080 }
                    ?: metadata.videoQualities.firstOrNull { it.height == 720 }
                    ?: metadata.videoQualities.firstOrNull()
            }
            MediaTab.AUDIO -> metadata.audioQualities.firstOrNull()
        }
    }

    private fun buildFriendlyError(raw: String?): String {
        val text = raw?.trim().orEmpty()
        val lower = text.lowercase()
        return when {
            lower.contains("unable to resolve host") || lower.contains("network is unreachable") ->
                "Нет подключения к интернету. Проверьте сеть или VPN."
            lower.contains("private video") ->
                "Это приватное видео — скачать его нельзя."
            lower.contains("video unavailable") ->
                "Видео недоступно или удалено."
            lower.contains("sign in to confirm") ->
                "YouTube запросил авторизацию для этого видео. Попробуйте обновить yt-dlp кнопкой в правом верхнем углу."
            text.isNotBlank() -> text.take(220)
            else -> "Не удалось получить список качеств. Попробуйте обновить yt-dlp или проверить ссылку."
        }
    }
}
