package com.saverapp

import android.app.Application
import com.saverapp.model.EngineState
import com.saverapp.storage.HistoryStore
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

class SaverApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineState = MutableStateFlow<EngineState>(EngineState.Initializing)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    lateinit var historyStore: HistoryStore
        private set

    override fun onCreate() {
        super.onCreate()
        historyStore = HistoryStore(this)
        initializeEngine()
    }

    fun initializeEngine() {
        _engineState.value = EngineState.Initializing
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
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
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> "yt-dlp успешно обновлён"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "У вас уже установлена последняя версия yt-dlp"
            null -> "Проверка обновлений завершена"
        }
    }
}
