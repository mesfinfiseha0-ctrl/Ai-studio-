package com.example.amharicvideoeditor.engine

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
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.example.MainActivity
import com.example.R
import com.example.amharicvideoeditor.domain.ExportConfig
import com.example.amharicvideoeditor.domain.ExportState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Lifecycle-independent foreground service that runs Media3 MP4 exports safely
 * even if the user switches apps on a mid-range Android device.
 */
@UnstableApi
class ExportForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exportJob: Job? = null
    private lateinit var pipeline: VideoExportPipeline
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        pipeline = VideoExportPipeline(
            context = applicationContext,
            media3Engine = Media3ExportEngine(applicationContext),
        )
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_EXPORT -> {
                exportJob?.cancel()
                exportJob = null
                ExportCoordinator.updateState(ExportState.Cancelled)
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_START_EXPORT -> {
                val config = ExportCoordinator.pendingConfig
                if (config == null) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                promoteToForeground(buildNotification("Preparing MP4 export...", 0, indeterminate = true))
                startExportJob(config)
            }
        }
        return START_NOT_STICKY
    }

    private fun startExportJob(config: ExportConfig) {
        exportJob?.cancel()
        exportJob = serviceScope.launch {
            pipeline.export(config).collect { state ->
                ExportCoordinator.updateState(state)
                when (state) {
                    is ExportState.Preparing -> {
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildNotification("Preparing video...", 0, indeterminate = true),
                        )
                    }
                    is ExportState.Exporting -> {
                        val pct = (state.progress * 100).toInt().coerceIn(0, 100)
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildNotification("Exporting (${state.engine}) $pct%", pct, indeterminate = false),
                        )
                    }
                    is ExportState.Completed -> {
                        notificationManager.notify(
                            NOTIFICATION_ID_RESULT,
                            buildResultNotification("Export Complete", "Saved to Movies/AmharicVideoEditor"),
                        )
                        stopSelfCleanly()
                    }
                    is ExportState.Failed -> {
                        notificationManager.notify(
                            NOTIFICATION_ID_RESULT,
                            buildResultNotification("Export Failed", state.reason),
                        )
                        stopSelfCleanly()
                    }
                    is ExportState.Cancelled -> {
                        stopSelfCleanly()
                    }
                    is ExportState.Idle -> Unit
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopSelfCleanly() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.export_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.export_channel_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ExportForegroundService::class.java).apply { action = ACTION_CANCEL_EXPORT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .addAction(0, getString(R.string.cancel_export), cancelIntent)
            .build()
    }

    private fun buildResultNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        exportJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "fidel_cut_export_channel"
        private const val NOTIFICATION_ID = 4101
        private const val NOTIFICATION_ID_RESULT = 4102
        const val ACTION_START_EXPORT = "com.example.amharicvideoeditor.START_EXPORT"
        const val ACTION_CANCEL_EXPORT = "com.example.amharicvideoeditor.CANCEL_EXPORT"

        fun start(context: Context, config: ExportConfig) {
            ExportCoordinator.pendingConfig = config
            val intent = Intent(context, ExportForegroundService::class.java).apply {
                action = ACTION_START_EXPORT
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, ExportForegroundService::class.java).apply {
                action = ACTION_CANCEL_EXPORT
            }
            context.startService(intent)
        }
    }
}
