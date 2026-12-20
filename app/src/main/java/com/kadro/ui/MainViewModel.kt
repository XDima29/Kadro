package com.kadro.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kadro.KadroApplication
import com.kadro.download.DownloadCoordinator
import com.kadro.engine.YouTubeEngine
import com.kadro.model.AccentPalette
import com.kadro.model.AppAppearance
import com.kadro.model.AudioTrackOption
import com.kadro.model.DownloadRecord
import com.kadro.model.DownloadState
import com.kadro.model.EngineState
import com.kadro.model.QualityOption
import com.kadro.model.ThemeMode
import com.kadro.model.VideoMetadata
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
    val selectedAudioTrackId: String? = null,
    val splitByChapters: Boolean = false,
    val selectedChapterIndices: Set<Int> = emptySet(),
    val isUpdatingEngine: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val selectedAudioTrack: AudioTrackOption?
        get() = metadata?.audioTracks?.firstOrNull { it.id == selectedAudioTrackId }
            ?: metadata?.audioTracks?.firstOrNull { it.isDefault }
            ?: metadata?.audioTracks?.firstOrNull()

    val activeQualities: List<QualityOption>
        get() = when (selectedTab) {
            MediaTab.VIDEO -> metadata?.videoQualities.orEmpty()
            MediaTab.AUDIO -> {
                selectedAudioTrack?.trackFormats?.takeIf { it.isNotEmpty() }
                    ?: metadata?.audioQualities.orEmpty()
            }
        }

    val selectedQuality: QualityOption?
        get() = activeQualities.firstOrNull { it.id == selectedQualityId }
            ?: activeQualities.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val kadroApp: KadroApplication = application as KadroApplication

    val engineState: StateFlow<EngineState> = kadroApp.engineState
    val ytDlpVersion: StateFlow<String?> = kadroApp.ytDlpVersion
    val downloadState: StateFlow<DownloadState> = DownloadCoordinator.state
    val history: StateFlow<List<DownloadRecord>> = kadroApp.historyStore.records
    val appearance: StateFlow<AppAppearance> = kadroApp.themeStore.appearance

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    fun setThemeMode(mode: ThemeMode) = kadroApp.themeStore.setThemeMode(mode)

    fun setAccentPalette(palette: AccentPalette) = kadroApp.themeStore.setAccentPalette(palette)

    fun setUseDynamicColor(enabled: Boolean) = kadroApp.themeStore.setUseDynamicColor(enabled)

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
                selectedAudioTrackId = null,
                splitByChapters = false,
                selectedChapterIndices = emptySet(),
            )
        }
    }

    fun onSharedText(rawText: String) {
        val extracted = YouTubeEngine.extractUrl(rawText) ?: rawText.trim()
        if (extracted.isBlank()) return
        _uiState.update { it.copy(urlInput = extracted, fetchError = null) }
        viewModelScope.launch {
            engineState.first { it is EngineState.Ready }
            fetchFormats()
        }
    }

    fun retryEngineInit() {
        kadroApp.initializeEngine()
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
                    selectedAudioTrackId = null,
                    splitByChapters = false,
                    selectedChapterIndices = emptySet(),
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
                val defaultAudioTrack = metadata.audioTracks.firstOrNull { it.isDefault }
                    ?: metadata.audioTracks.firstOrNull()
                val defaultQuality = pickDefaultQuality(metadata, defaultTab, defaultAudioTrack)
                val allChapterIndices = metadata.chapters.map { it.index }.toSet()

                _uiState.update {
                    it.copy(
                        isFetching = false,
                        metadata = metadata,
                        selectedTab = defaultTab,
                        selectedQualityId = defaultQuality?.id,
                        selectedAudioTrackId = defaultAudioTrack?.id,
                        splitByChapters = false,
                        selectedChapterIndices = allChapterIndices,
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
            val track = state.selectedAudioTrack
            val list = when (tab) {
                MediaTab.VIDEO -> state.metadata?.videoQualities.orEmpty()
                MediaTab.AUDIO -> track?.trackFormats?.takeIf { it.isNotEmpty() }
                    ?: state.metadata?.audioQualities.orEmpty()
            }
            val currentStillValid = list.any { it.id == state.selectedQualityId }
            val nextId = if (currentStillValid) {
                state.selectedQualityId
            } else {
                state.metadata?.let { pickDefaultQuality(it, tab, track)?.id }
            }
            state.copy(selectedTab = tab, selectedQualityId = nextId)
        }
    }

    fun selectQuality(qualityId: String) {
        _uiState.update { it.copy(selectedQualityId = qualityId) }
    }

    fun selectAudioTrack(trackId: String) {
        _uiState.update { state ->
            val metadata = state.metadata ?: return@update state
            val track = metadata.audioTracks.firstOrNull { it.id == trackId } ?: return@update state
            val nextQualityId = if (state.selectedTab == MediaTab.AUDIO) {
                track.trackFormats.firstOrNull()?.id ?: state.selectedQualityId
            } else {
                state.selectedQualityId
            }
            state.copy(
                selectedAudioTrackId = track.id,
                selectedQualityId = nextQualityId,
            )
        }
    }

    fun setSplitByChapters(enabled: Boolean) {
        _uiState.update { state ->
            val indices = if (enabled && state.selectedChapterIndices.isEmpty()) {
                state.metadata?.chapters?.map { it.index }?.toSet().orEmpty()
            } else {
                state.selectedChapterIndices
            }
            state.copy(splitByChapters = enabled, selectedChapterIndices = indices)
        }
    }

    fun toggleChapter(chapterIndex: Int) {
        _uiState.update { state ->
            val next = state.selectedChapterIndices.toMutableSet()
            if (!next.add(chapterIndex)) {
                next.remove(chapterIndex)
            }
            state.copy(selectedChapterIndices = next)
        }
    }

    fun selectAllChapters() {
        _uiState.update { state ->
            val all = state.metadata?.chapters?.map { it.index }?.toSet().orEmpty()
            state.copy(selectedChapterIndices = all)
        }
    }

    fun clearSelectedChapters() {
        _uiState.update { it.copy(selectedChapterIndices = emptySet()) }
    }

    fun startDownload(context: Context) {
        val state = _uiState.value
        val metadata = state.metadata ?: return
        val quality = state.selectedQuality ?: return
        if (DownloadCoordinator.isBusy()) {
            _uiState.update { it.copy(snackbarMessage = "Дождитесь завершения текущей загрузки") }
            return
        }
        if (state.splitByChapters && metadata.chapters.isNotEmpty() && state.selectedChapterIndices.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Выберите хотя бы один клип по таймкодам") }
            return
        }
        DownloadCoordinator.startDownload(
            context = context.applicationContext,
            metadata = metadata,
            quality = quality,
            audioTrack = state.selectedAudioTrack,
            splitByChapters = state.splitByChapters,
            selectedChapterIndices = state.selectedChapterIndices,
        )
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
                kadroApp.updateYtDlp()
            } catch (t: Throwable) {
                "Ошибка обновления yt-dlp: ${t.message ?: "проверьте интернет"}"
            }
            _uiState.update { it.copy(isUpdatingEngine = false, snackbarMessage = message) }
        }
    }

    fun removeHistoryItem(id: String) {
        kadroApp.historyStore.removeRecord(id)
    }

    fun clearHistory() {
        kadroApp.historyStore.clearAll()
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun pickDefaultQuality(
        metadata: VideoMetadata,
        tab: MediaTab,
        track: AudioTrackOption?,
    ): QualityOption? {
        return when (tab) {
            MediaTab.VIDEO -> {
                metadata.videoQualities.firstOrNull { it.height == 1080 }
                    ?: metadata.videoQualities.firstOrNull { it.height == 720 }
                    ?: metadata.videoQualities.firstOrNull()
            }
            MediaTab.AUDIO -> {
                track?.trackFormats?.firstOrNull() ?: metadata.audioQualities.firstOrNull()
            }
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
                "YouTube запросил авторизацию для этого видео. Попробуйте обновить yt-dlp в разделе «Оформление»."
            text.isNotBlank() -> text.take(220)
            else -> "Не удалось получить список качеств. Попробуйте обновить yt-dlp или проверить ссылку."
        }
    }
}
