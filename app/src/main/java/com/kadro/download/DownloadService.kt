package com.kadro.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.kadro.KadroApplication
import com.kadro.MainActivity
import com.kadro.R
import com.kadro.engine.DownloadOutput
import com.kadro.engine.YouTubeEngine
import com.kadro.model.DownloadRecord
import com.kadro.model.DownloadState
import com.kadro.storage.MediaSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var activeProcessId: String? = null
    private val cancelledByUser = AtomicBoolean(false)

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val task = DownloadCoordinator.consumePendingTask()
                if (task == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startTask(task)
            }
            ACTION_CANCEL -> {
                cancelActiveTask()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTask(task: PendingDownloadTask) {
        cancelledByUser.set(false)
        activeProcessId = task.processId

        val initialNotification = buildProgressNotification(
            title = task.metadata.title,
            text = "Подготовка (${task.quality.label})...",
            progress = -1,
        )
        startForegroundCompat(NOTIFICATION_ID_PROGRESS, initialNotification)

        activeJob?.cancel()
        activeJob = serviceScope.launch {
            val workDir = File(cacheDir, "dl_${task.processId}")
            try {
                var lastNotifyTime = 0L
                val expectedClips = if (task.splitByChapters) {
                    if (task.selectedChapterIndices.isNotEmpty()) {
                        task.selectedChapterIndices.size
                    } else {
                        task.metadata.chapters.size
                    }
                } else {
                    0
                }

                val output = YouTubeEngine.download(
                    url = task.metadata.url,
                    quality = task.quality,
                    audioTrack = task.audioTrack,
                    splitByChapters = task.splitByChapters,
                    selectedChapterIndices = task.selectedChapterIndices,
                    workDir = workDir,
                    processId = task.processId,
                    onProgress = { progress, etaSeconds, line, isMerging, isSplitting ->
                        if (cancelledByUser.get()) return@download
                        val now = SystemClock.elapsedRealtime()
                        when {
                            isSplitting -> {
                                DownloadCoordinator.updateState(
                                    DownloadState.SplittingChapters(task.metadata.title, expectedClips)
                                )
                                if (now - lastNotifyTime > 300L) {
                                    lastNotifyTime = now
                                    notificationManager.notify(
                                        NOTIFICATION_ID_PROGRESS,
                                        buildProgressNotification(
                                            title = task.metadata.title,
                                            text = "Нарезка по таймкодам ($expectedClips клипов)...",
                                            progress = -1,
                                        )
                                    )
                                }
                            }
                            isMerging -> {
                                DownloadCoordinator.updateState(
                                    DownloadState.Merging(task.metadata.title, task.quality.label)
                                )
                                if (now - lastNotifyTime > 300L) {
                                    lastNotifyTime = now
                                    notificationManager.notify(
                                        NOTIFICATION_ID_PROGRESS,
                                        buildProgressNotification(
                                            title = task.metadata.title,
                                            text = "Обработка и склейка (FFmpeg)...",
                                            progress = -1,
                                        )
                                    )
                                }
                            }
                            else -> {
                                val clamped = progress.coerceIn(0f, 100f)
                                val statusText = formatProgressStatus(clamped, etaSeconds, line)
                                DownloadCoordinator.updateState(
                                    DownloadState.Downloading(
                                        title = task.metadata.title,
                                        qualityLabel = task.quality.label,
                                        progress = clamped,
                                        etaSeconds = etaSeconds,
                                        statusText = statusText,
                                    )
                                )
                                if (now - lastNotifyTime > 300L) {
                                    lastNotifyTime = now
                                    notificationManager.notify(
                                        NOTIFICATION_ID_PROGRESS,
                                        buildProgressNotification(
                                            title = task.metadata.title,
                                            text = statusText,
                                            progress = clamped.roundToInt(),
                                        )
                                    )
                                }
                            }
                        }
                    }
                )

                if (cancelledByUser.get()) {
                    DownloadCoordinator.updateState(DownloadState.Cancelled)
                    return@launch
                }

                DownloadCoordinator.updateState(DownloadState.Saving(task.metadata.title))
                notificationManager.notify(
                    NOTIFICATION_ID_PROGRESS,
                    buildProgressNotification(
                        title = task.metadata.title,
                        text = if (task.splitByChapters) {
                            "Сохранение клипов в Загрузки/Kadro..."
                        } else {
                            "Сохранение в Загрузки/Kadro..."
                        },
                        progress = -1,
                    )
                )

                val record = when (output) {
                    is DownloadOutput.SingleFile -> {
                        val saved = MediaSaver.saveToDownloads(
                            context = applicationContext,
                            sourceFile = output.file,
                            videoTitle = task.metadata.title,
                            qualityTag = task.quality.label,
                            isAudioOnly = task.quality.isAudioOnly,
                        )
                        DownloadRecord(
                            id = UUID.randomUUID().toString(),
                            title = task.metadata.title,
                            uploader = task.metadata.uploader,
                            qualityLabel = task.quality.label,
                            fileName = saved.fileName,
                            contentUri = saved.uri.toString(),
                            mimeType = saved.mimeType,
                            fileSizeBytes = saved.fileSizeBytes,
                            timestampMillis = System.currentTimeMillis(),
                            isAudioOnly = task.quality.isAudioOnly,
                            thumbnailUrl = task.metadata.thumbnailUrl,
                            audioTrackLabel = task.audioTrack?.takeIf { task.metadata.audioTracks.size > 1 }?.label,
                            chaptersCount = 0,
                            folderPath = saved.folderDisplayPath,
                        )
                    }
                    is DownloadOutput.ChapterFiles -> {
                        val subfolder = MediaSaver.sanitizeFolderName(task.metadata.title)
                        val savedList = output.files.map { chapterFile ->
                            MediaSaver.saveToDownloads(
                                context = applicationContext,
                                sourceFile = chapterFile,
                                videoTitle = task.metadata.title,
                                qualityTag = task.quality.label,
                                isAudioOnly = task.quality.isAudioOnly,
                                subfolderName = subfolder,
                                customBaseName = chapterFile.nameWithoutExtension,
                            )
                        }
                        val firstSaved = savedList.first()
                        val totalBytes = savedList.sumOf { it.fileSizeBytes }
                        DownloadRecord(
                            id = UUID.randomUUID().toString(),
                            title = task.metadata.title,
                            uploader = task.metadata.uploader,
                            qualityLabel = task.quality.label,
                            fileName = "${savedList.size} клипов • $subfolder",
                            contentUri = firstSaved.uri.toString(),
                            mimeType = firstSaved.mimeType,
                            fileSizeBytes = totalBytes,
                            timestampMillis = System.currentTimeMillis(),
                            isAudioOnly = task.quality.isAudioOnly,
                            thumbnailUrl = task.metadata.thumbnailUrl,
                            audioTrackLabel = task.audioTrack?.takeIf { task.metadata.audioTracks.size > 1 }?.label,
                            chaptersCount = savedList.size,
                            folderPath = firstSaved.folderDisplayPath,
                        )
                    }
                }

                (application as KadroApplication).historyStore.addRecord(record)
                DownloadCoordinator.updateState(DownloadState.Completed(record))
                postCompletionNotification(record)
            } catch (_: CancellationException) {
                DownloadCoordinator.updateState(DownloadState.Cancelled)
            } catch (t: Throwable) {
                if (cancelledByUser.get()) {
                    DownloadCoordinator.updateState(DownloadState.Cancelled)
                } else {
                    val cleanMessage = t.message?.trim().takeUnless { it.isNullOrBlank() }
                        ?: "Ошибка во время загрузки."
                    DownloadCoordinator.updateState(DownloadState.Failed(cleanMessage))
                    postFailureNotification(task.metadata.title, cleanMessage)
                }
            } finally {
                workDir.deleteRecursively()
                DownloadCoordinator.clearTask()
                activeProcessId = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun cancelActiveTask() {
        cancelledByUser.set(true)
        activeProcessId?.let { pid ->
            serviceScope.launch {
                runCatching { YouTubeEngine.cancel(pid) }
            }
        }
        activeJob?.cancel()
        DownloadCoordinator.updateState(DownloadState.Cancelled)
        DownloadCoordinator.clearTask()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notificationId: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = Intent(this, DownloadService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPending = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "Отмена", cancelPending)

        if (progress < 0) {
            builder.setProgress(100, 0, true)
        } else {
            builder.setProgress(100, progress, false)
        }
        return builder.build()
    }

    private fun postCompletionNotification(record: DownloadRecord) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(record.contentUri), record.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPending = PendingIntent.getActivity(
            this,
            record.id.hashCode(),
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val summaryText = if (record.chaptersCount > 0) {
            "${record.chaptersCount} клипов сохранено в ${record.folderPath ?: "Загрузки/Kadro"}"
        } else {
            "${record.title} (${record.qualityLabel})"
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Загрузка завершена")
            .setContentText(summaryText)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        notificationManager.notify(record.id.hashCode(), notification)
    }

    private fun postFailureNotification(title: String, error: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Ошибка загрузки: $title")
            .setContentText(error.take(120))
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }

    private fun createNotificationChannels() {
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Активные загрузки",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Отображение прогресса скачивания видео и аудио"
        }

        val resultChannel = NotificationChannel(
            CHANNEL_RESULT,
            "Завершённые загрузки",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Уведомления об успешном скачивании или ошибках"
        }

        notificationManager.createNotificationChannel(progressChannel)
        notificationManager.createNotificationChannel(resultChannel)
    }

    private fun formatProgressStatus(progress: Float, etaSeconds: Long, line: String): String {
        val pct = "${progress.roundToInt()}%"
        val eta = if (etaSeconds > 0) " • осталось ${formatEta(etaSeconds)}" else ""
        val speedMatch = SPEED_REGEX.find(line)?.value
        val speed = if (speedMatch != null) " • $speedMatch" else ""
        return "Загрузка: $pct$speed$eta"
    }

    private fun formatEta(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return if (mins > 0) "${mins}м ${secs}с" else "${secs}с"
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.kadro.action.START_DOWNLOAD"
        const val ACTION_CANCEL = "com.kadro.action.CANCEL_DOWNLOAD"
        private const val CHANNEL_PROGRESS = "kadro_progress_channel"
        private const val CHANNEL_RESULT = "kadro_result_channel"
        private const val NOTIFICATION_ID_PROGRESS = 1001
        private const val NOTIFICATION_ID_ERROR = 1002
        private val SPEED_REGEX = Regex("""\d+(?:\.\d+)?\s*[KMG]i?B/s""", RegexOption.IGNORE_CASE)
    }
}
