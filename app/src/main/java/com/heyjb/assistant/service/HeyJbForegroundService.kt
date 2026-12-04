package com.heyjb.assistant.service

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
import com.example.HeyJbApplication
import com.example.MainActivity
import com.example.R
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.AssistantVisualState
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HeyJbForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    private val coordinator: AssistantCoordinator
        get() = (application as HeyJbApplication).container.assistantCoordinator

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                coordinator.deactivateAssistant(speakConfirmation = false)
                coordinator.setServiceRunning(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ACTIVATE -> {
                ensureForegroundStarted()
                coordinator.setServiceRunning(true)
                coordinator.activateManually(startListeningNow = false)
            }
            ACTION_DEACTIVATE -> {
                ensureForegroundStarted()
                coordinator.deactivateAssistant(speakConfirmation = true)
            }
            else -> {
                ensureForegroundStarted()
                coordinator.setServiceRunning(true)
            }
        }

        if (stateJob == null) {
            stateJob = serviceScope.launch {
                coordinator.runtimeState.collectLatest { state ->
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }

        return START_STICKY
    }

    private fun ensureForegroundStarted() {
        val notification = buildNotification(coordinator.runtimeState.value)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            PermissionUtils.hasMicrophone(this)
        ) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.onFailure {
            // On Android 14+, if started without microphone permission or from restricted background state,
            // fall back cleanly to non-microphone foreground notification or stop safely.
            runCatching {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
            }.onFailure {
                coordinator.setServiceRunning(false)
                stopSelf()
            }
        }
    }

    private fun buildNotification(state: AssistantRuntimeState): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isActive = state.operatingMode == AssistantOperatingMode.ACTIVE
        val title = if (isActive) {
            val sub = when (state.visualState) {
                AssistantVisualState.LISTENING -> "Listening"
                AssistantVisualState.PROCESSING -> "Processing"
                AssistantVisualState.SPEAKING -> "Speaking"
                AssistantVisualState.ERROR -> "Attention needed"
                else -> "Active"
            }
            "Hey JB • $sub"
        } else {
            "Hey JB • Inactive Standby"
        }

        val toggleActionIntent = Intent(this, HeyJbForegroundService::class.java).apply {
            action = if (isActive) ACTION_DEACTIVATE else ACTION_ACTIVATE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, HeyJbForegroundService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(if (isActive) state.statusMessage else state.wakeStatusNote)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                0,
                if (isActive) "Deactivate" else "Activate",
                togglePending
            )
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        coordinator.setServiceRunning(false)
        coordinator.wakeWordEngine.stopStandby()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "hey_jb_assistant_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START_SERVICE = "com.heyjb.assistant.START_SERVICE"
        const val ACTION_STOP_SERVICE = "com.heyjb.assistant.STOP_SERVICE"
        const val ACTION_ACTIVATE = "com.heyjb.assistant.ACTIVATE"
        const val ACTION_DEACTIVATE = "com.heyjb.assistant.DEACTIVATE"

        fun start(context: Context) {
            val intent = Intent(context, HeyJbForegroundService::class.java).apply {
                action = ACTION_START_SERVICE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, HeyJbForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
}
