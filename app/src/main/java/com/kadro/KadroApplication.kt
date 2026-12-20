package com.kadro

import android.app.Application
import com.kadro.model.EngineState
import com.kadro.storage.HistoryStore
import com.kadro.storage.ThemeStore
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class KadroApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineState = MutableStateFlow<EngineState>(EngineState.Initializing)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _ytDlpVersion = MutableStateFlow<String?>(null)
    val ytDlpVersion: StateFlow<String?> = _ytDlpVersion.asStateFlow()

    lateinit var historyStore: HistoryStore
        private set

    lateinit var themeStore: ThemeStore
        private set

    override fun onCreate() {
        super.onCreate()
        historyStore = HistoryStore(this)
        themeStore = ThemeStore(this)
        initializeEngine()
    }

    fun initializeEngine() {
        _engineState.value = EngineState.Initializing
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                _ytDlpVersion.value = runCatching {
                    YoutubeDL.getInstance().version(applicationContext)
                }.getOrNull()
                _engineState.value = EngineState.Ready
            } catch (t: Throwable) {
                _engineState.value = EngineState.Error(
                    t.message ?: "Не удалось инициализировать движок yt-dlp."
                )
            }
        }
    }

    suspend fun updateYtDlp(): String = withContext(Dispatchers.IO) {
        val status = YoutubeDL.getInstance().updateYoutubeDL(
            applicationContext,
            YoutubeDL.UpdateChannel.STABLE,
        )
        _ytDlpVersion.value = runCatching {
            YoutubeDL.getInstance().version(applicationContext)
        }.getOrNull()
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> "yt-dlp успешно обновлён"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "У вас уже установлена последняя версия yt-dlp"
            null -> "Проверка обновлений завершена"
        }
    }
}
