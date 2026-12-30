package com.redplay.player.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.redplay.player.MainActivity
import com.redplay.player.RedPlayApp
import com.redplay.player.core.model.DownloadFormatKind
import com.redplay.player.core.model.DownloadFormatOption
import com.redplay.player.core.model.DownloadTask
import com.redplay.player.core.model.DownloadTaskStatus
import com.redplay.player.core.model.YtDlpProgressParser
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Background foreground service (`dataSync`) executing yt-dlp + FFmpeg downloads,
 * displaying live progress %, speed, and ETA notifications with Cancel support,
 * and publishing completed files straight into `Movies/RedPlay` or `Music/RedPlay`.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeCount = AtomicInteger(0)
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val cancelId = intent.getStringExtra(EXTRA_TASK_ID) ?: return START_NOT_STICKY
                val app = application as RedPlayApp
                app.youtubeDlManager.cancelProcess(cancelId)
                app.youtubeDlManager.updateTask(cancelId) {
                    it.copy(status = DownloadTaskStatus.CANCELED, speedLabel = "", etaLabel = "")
                }
                notificationManager?.cancel(cancelId.hashCode())
                if (activeCount.get() <= 0) stopSelf()
                return START_NOT_STICKY
            }

            ACTION_ENQUEUE -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: UUID.randomUUID().toString()
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Video"
                val selector = intent.getStringExtra(EXTRA_SELECTOR) ?: "best"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Best"
                val ext = intent.getStringExtra(EXTRA_EXT) ?: "mp4"
                val isAudioExtract = intent.getBooleanExtra(EXTRA_AUDIO_EXTRACT, false)
                val audioFormat = intent.getStringExtra(EXTRA_AUDIO_FORMAT)

                val option = DownloadFormatOption(
                    id = taskId,
                    formatSelector = selector,
                    label = label,
                    detail = "",
                    ext = ext,
                    kind = if (isAudioExtract) DownloadFormatKind.AUDIO else DownloadFormatKind.VIDEO,
                    isAudioExtract = isAudioExtract,
                    audioExtractFormat = audioFormat,
                )
                val task = DownloadTask(
                    id = taskId,
                    url = url,
                    title = title,
                    option = option,
                    status = DownloadTaskStatus.QUEUED,
                )
                val app = application as RedPlayApp
                app.youtubeDlManager.upsertTask(task)

                val initialNotif = buildNotification(task, "Preparing download…", indeterminate = true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_SERVICE_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIF_SERVICE_ID, initialNotif)
                }

                activeCount.incrementAndGet()
                scope.launch {
                    runDownload(task)
                    if (activeCount.decrementAndGet() <= 0) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runDownload(task: DownloadTask) {
        val manager = (application as RedPlayApp).youtubeDlManager
        val workDir = File(getExternalFilesDir(null) ?: filesDir, "redplay_dl_work/${task.id}").apply {
            mkdirs()
        }
        try {
            manager.ensureInitialized()
            manager.updateTask(task.id) { it.copy(status = DownloadTaskStatus.RUNNING) }

            val safeTitle = task.title
                .replace(Regex("""[\\/:*?"<>|]+"""), "_")
                .trim()
                .take(80)
                .ifEmpty { "RedPlay_Download" }

            val request = YoutubeDLRequest(task.url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--no-check-certificates")
                addOption("-f", task.option.formatSelector)
                if (task.option.isAudioExtract && !task.option.audioExtractFormat.isNullOrBlank()) {
                    addOption("-x")
                    addOption("--audio-format", task.option.audioExtractFormat)
                    addOption("--audio-quality", "0")
                } else if (task.option.ext.equals("mp4", true)) {
                    addOption("--merge-output-format", "mp4")
                }
                addOption("-o", "${workDir.absolutePath}/$safeTitle.%(ext)s")
            }

            YoutubeDL.getInstance().execute(request, processId = task.id) { progress, etaSec, line ->
                val parsed = YtDlpProgressParser.parseLine(line, progress, etaSec)
                manager.updateTask(task.id) { current ->
                    if (current.status == DownloadTaskStatus.CANCELED) return@updateTask current
                    current.copy(
                        status = if (parsed.merging) DownloadTaskStatus.MERGING else DownloadTaskStatus.RUNNING,
                        progressPercent = parsed.percent ?: current.progressPercent,
                        speedLabel = parsed.speed ?: current.speedLabel,
                        etaLabel = parsed.eta ?: current.etaLabel,
                    )
                }
                val snap = manager.getTask(task.id)
                if (snap != null && snap.status != DownloadTaskStatus.CANCELED) {
                    val text = when {
                        snap.status == DownloadTaskStatus.MERGING -> "Processing & merging…"
                        snap.speedLabel.isNotBlank() && snap.etaLabel.isNotBlank() ->
                            "${snap.progressPercent.toInt()}% • ${snap.speedLabel} • ETA ${snap.etaLabel}"
                        snap.speedLabel.isNotBlank() ->
                            "${snap.progressPercent.toInt()}% • ${snap.speedLabel}"
                        else -> "${snap.progressPercent.toInt()}%"
                    }
                    notificationManager?.notify(
                        NOTIF_SERVICE_ID,
                        buildNotification(snap, text, indeterminate = snap.progressPercent <= 0f),
                    )
                }
            }

            val currentStatus = manager.getTask(task.id)?.status
            if (currentStatus == DownloadTaskStatus.CANCELED) {
                workDir.deleteRecursively()
                return
            }

            val outputFile = workDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.maxByOrNull { it.length() }
                ?: error("Download completed but no output file was found")

            val (savedUri, displayPath) = publishToRedPlayFolder(outputFile, task.option.isAudioExtract)
            workDir.deleteRecursively()

            manager.updateTask(task.id) {
                it.copy(
                    status = DownloadTaskStatus.COMPLETED,
                    progressPercent = 100f,
                    speedLabel = "",
                    etaLabel = "",
                    savedUri = savedUri,
                    savedDisplayPath = displayPath,
                )
            }
            manager.notifyLibraryRefresh()
            showFinishedNotification(task.title, "Saved to $displayPath")
        } catch (e: Exception) {
            workDir.deleteRecursively()
            val status = manager.getTask(task.id)?.status
            if (status != DownloadTaskStatus.CANCELED) {
                val msg = e.message?.take(140) ?: "Download failed"
                manager.updateTask(task.id) {
                    it.copy(status = DownloadTaskStatus.FAILED, errorMessage = msg, speedLabel = "", etaLabel = "")
                }
                showFinishedNotification(task.title, "Failed: $msg")
            }
        }
    }

    private fun publishToRedPlayFolder(source: File, isAudio: Boolean): Pair<String, String> {
        val ext = source.extension.lowercase().ifEmpty { if (isAudio) "mp3" else "mp4" }
        val mime = when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            else -> if (isAudio) "audio/*" else "video/*"
        }
        val relBase = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val relPath = "$relBase/RedPlay"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = contentResolver
            val uri = resolver.insert(collection, values) ?: error("Could not create MediaStore entry")
            FileInputStream(source).use { input ->
                resolver.openOutputStream(uri)?.use { output -> input.copyTo(output, 64 * 1024) }
                    ?: error("Could not write downloaded file")
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri.toString() to "$relPath/${source.name}"
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(relBase), "RedPlay").apply {
                mkdirs()
            }
            val target = File(dir, source.name)
            source.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(this, arrayOf(target.absolutePath), arrayOf(mime), null)
            return Uri.fromFile(target).toString() to "$relPath/${source.name}"
        }
    }

    private fun buildNotification(task: DownloadTask, text: String, indeterminate: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            task.id.hashCode(),
            Intent(this, DownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, task.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(task.title)
            .setContentText(text)
            .setProgress(100, task.progressPercent.toInt().coerceIn(0, 100), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            .build()
    }

    private fun showFinishedNotification(title: String, text: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        notificationManager?.notify((title + System.currentTimeMillis()).hashCode(), notif)
    }

    private fun createChannel() {
        val ch = NotificationChannel(
            CHANNEL_DOWNLOADS,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Video and audio download progress"
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(ch)
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "redplay_downloads"
        private const val NOTIF_SERVICE_ID = 4201
        private const val ACTION_ENQUEUE = "com.redplay.player.ACTION_ENQUEUE_DOWNLOAD"
        private const val ACTION_CANCEL = "com.redplay.player.ACTION_CANCEL_DOWNLOAD"
        private const val EXTRA_TASK_ID = "task_id"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SELECTOR = "selector"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_EXT = "ext"
        private const val EXTRA_AUDIO_EXTRACT = "audio_extract"
        private const val EXTRA_AUDIO_FORMAT = "audio_format"

        fun enqueue(context: Context, url: String, title: String, option: DownloadFormatOption): String {
            val taskId = UUID.randomUUID().toString()
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_ENQUEUE
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SELECTOR, option.formatSelector)
                putExtra(EXTRA_LABEL, option.label)
                putExtra(EXTRA_EXT, option.ext)
                putExtra(EXTRA_AUDIO_EXTRACT, option.isAudioExtract)
                putExtra(EXTRA_AUDIO_FORMAT, option.audioExtractFormat)
            }
            ContextCompat.startForegroundService(context, intent)
            return taskId
        }

        fun cancel(context: Context, taskId: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }
    }
}
