package com.motionforge.infrastructure.export

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.motionforge.R
import com.motionforge.infrastructure.mediacodec.HardwareEncoder
import com.motionforge.domain.repository.ExportCodec
import com.motionforge.domain.repository.ExportResolution
import com.motionforge.domain.repository.IExportRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import java.io.File

/**
 * Foreground service for long-running video export.
 * Required for exports > 3 minutes.
 */
class ExportForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "motionforge_export"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.motionforge.action.START_EXPORT"
        const val ACTION_CANCEL = "com.motionforge.action.CANCEL_EXPORT"

        const val EXTRA_OUTPUT_PATH = "output_path"
        const val EXTRA_PROJECT_ID = "project_id"
    }

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var currentExportJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Timber.d("ExportForegroundService: created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val outputPath = intent.getStringExtra(EXTRA_OUTPUT_PATH) ?: return START_NOT_STICKY
                val projectId = intent.getStringExtra(EXTRA_PROJECT_ID) ?: return START_NOT_STICKY
                startForeground(NOTIFICATION_ID, createNotification("Exporting...", 0f))
            }
            ACTION_CANCEL -> {
                cancelCurrentExport()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Video Export",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Video export progress"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String, progress: Float): android.app.Notification {
        val cancelIntent = Intent(this, ExportForegroundService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this, 0, cancelIntent, PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MotionForge Export")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setProgress(100, (progress * 100).toInt(), false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun cancelCurrentExport() {
        currentExportJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
