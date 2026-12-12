package io.github.xgifsaver.save

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import io.github.xgifsaver.R
import io.github.xgifsaver.XGifSaverApp
import io.github.xgifsaver.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Keeps the process alive while the SaveQueue runs, showing progress in a notification. */
class SaveService : LifecycleService() {
    companion object {
        private const val CHANNEL = "saving"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SaveService::class.java))
        }
    }

    private var worker: Job? = null
    private var lastStartId = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "保存进度", NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification("准备中…", 0),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (worker?.isActive != true) {
            val queue = (application as XGifSaverApp).saveQueue
            worker = lifecycleScope.launch {
                queue.runPending { job ->
                    val p = (job.state as? JobState.Running)?.progress ?: 1f
                    manager.notify(NOTIFICATION_ID, notification("正在保存 ${GifStore.fileName(job.gif)}", (p * 100).toInt()))
                }
                ServiceCompat.stopForeground(this@SaveService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf(lastStartId)
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(text: String, percent: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("正在转码 GIF")
            .setContentText(text)
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
}
