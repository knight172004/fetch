package com.knight.fetch.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.knight.fetch.FetchApp
import com.knight.fetch.MainActivity
import com.knight.fetch.R
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.data.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloads = (applicationContext as FetchApp).container.downloads

        when (intent?.action) {
            ACTION_PAUSE -> {
                intent.getStringExtra(EXTRA_TASK_ID)?.let(downloads::pause)
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                intent.getStringExtra(EXTRA_TASK_ID)?.let(downloads::cancel)
                return START_NOT_STICKY
            }
        }

        val currentActive = activeTasks(downloads.tasks.value)
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(currentActive),
            foregroundType,
        )
        isRunning = true

        if (watcher == null) {
            watcher = scope.launch {
                downloads.tasks.collectLatest { list ->
                    val running = activeTasks(list)
                    if (running.isEmpty()) {
                        isRunning = false
                        stopSelf()
                    } else {
                        notificationManager().notify(NOTIFICATION_ID, buildNotification(running))
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        (applicationContext as FetchApp).container.downloads.pauseAllActive()
        isRunning = false
        stopSelf(startId)
    }

    override fun onDestroy() {
        isRunning = false
        watcher?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun activeTasks(list: List<DownloadTask>): List<DownloadTask> = list.filter {
        it.status == TaskStatus.RUNNING.name ||
            it.status == TaskStatus.FETCHING.name ||
            it.status == TaskStatus.QUEUED.name
    }

    private fun notificationManager() =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_downloads),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            }
            notificationManager().createNotificationChannel(channel)
        }
    }

    private fun buildNotification(running: List<DownloadTask>): Notification {
        val task = running.firstOrNull { it.status == TaskStatus.RUNNING.name }
            ?: running.firstOrNull { it.status == TaskStatus.FETCHING.name }
            ?: running.firstOrNull()
        val extraCount = (running.size - 1).coerceAtLeast(0)

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val baseTitle = task?.let { "Downloading ${it.title.ifBlank { "video" }}" } ?: "Fetch is downloading"
        val title = if (extraCount > 0) "$baseTitle (+$extraCount more)" else baseTitle
        val percent = ((task?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
        val detail = when {
            task == null -> "Starting"
            task.status == TaskStatus.FETCHING.name -> "Reading the page"
            task.status == TaskStatus.QUEUED.name -> "Waiting in queue"
            else -> buildString {
                append(percent).append("%")
                if (task.speed.isNotBlank()) append(" · ").append(task.speed)
            }
        }
        val indeterminate = task == null ||
            task.status == TaskStatus.FETCHING.name ||
            task.status == TaskStatus.QUEUED.name

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setProgress(100, percent, indeterminate)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (task != null) {
            val pauseIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, DownloadService::class.java)
                    .setAction(ACTION_PAUSE)
                    .putExtra(EXTRA_TASK_ID, task.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val cancelIntent = PendingIntent.getService(
                this,
                2,
                Intent(this, DownloadService::class.java)
                    .setAction(ACTION_CANCEL)
                    .putExtra(EXTRA_TASK_ID, task.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Pause", pauseIntent)
            builder.addAction(0, "Cancel", cancelIntent)
        }

        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "fetch_downloads"
        private const val NOTIFICATION_ID = 41
        private const val ACTION_PAUSE = "com.knight.fetch.action.PAUSE"
        private const val ACTION_CANCEL = "com.knight.fetch.action.CANCEL"
        private const val EXTRA_TASK_ID = "task_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (isRunning) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            } catch (ignored: Throwable) {
            }
        }

        fun stop(context: Context) {
            if (!isRunning) return
            try {
                isRunning = false
                context.stopService(Intent(context, DownloadService::class.java))
            } catch (ignored: Throwable) {
            }
        }
    }
}
