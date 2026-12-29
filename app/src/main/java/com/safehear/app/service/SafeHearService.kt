package com.safehear.app.service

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
import com.safehear.app.MainActivity
import com.safehear.app.R
import com.safehear.app.audio.AudioMonitorEngine
import com.safehear.app.model.AlertEvent
import com.safehear.app.model.HeadsetType
import com.safehear.app.model.MonitorMode
import com.safehear.app.model.SafeHearSettings
import com.safehear.app.model.SafeHearUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object SafeHearStateHolder {
    private val _uiState = MutableStateFlow(SafeHearUiState())
    val uiState: StateFlow<SafeHearUiState> = _uiState.asStateFlow()

    fun updateSettings(transform: (SafeHearSettings) -> SafeHearSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    fun setMonitoring(active: Boolean) {
        _uiState.update {
            it.copy(
                isMonitoring = active,
                isPassthroughActive = if (active) it.isPassthroughActive else false,
                currentDb = if (active) it.currentDb else 0
            )
        }
    }

    fun updateTelemetry(
        db: Int,
        floorDb: Int,
        passthroughActive: Boolean,
        headsetType: HeadsetType,
        headsetName: String
    ) {
        _uiState.update {
            it.copy(
                currentDb = db,
                ambientFloorDb = floorDb,
                isPassthroughActive = passthroughActive,
                headsetType = headsetType,
                headsetName = headsetName
            )
        }
    }

    fun updateHeadsetOnly(headsetType: HeadsetType, headsetName: String) {
        _uiState.update { it.copy(headsetType = headsetType, headsetName = headsetName) }
    }

    fun addAlert(event: AlertEvent) {
        _uiState.update { state ->
            val label = if (state.settings.isArabic) event.soundType.arLabel else event.soundType.enLabel
            val updatedList = (listOf(event) + state.alerts).take(30)
            state.copy(
                lastDetectedText = "$label (${event.decibels} dB)",
                alerts = updatedList
            )
        }
    }

    fun clearAlerts() {
        _uiState.update { it.copy(alerts = emptyList(), lastDetectedText = "") }
    }
}

class SafeHearService : Service() {

    companion object {
        const val ACTION_START = "com.safehear.app.ACTION_START"
        const val ACTION_STOP = "com.safehear.app.ACTION_STOP"
        private const val CHANNEL_ID = "safehear_monitor_channel"
        private const val NOTIF_ID = 1001

        fun startService(context: Context) {
            val intent = Intent(context, SafeHearService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, SafeHearService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private var engine: AudioMonitorEngine? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        engine = AudioMonitorEngine(
            context = applicationContext,
            getSettings = { SafeHearStateHolder.uiState.value.settings },
            onTelemetry = { db, floorDb, passthrough, headsetType, headsetName ->
                SafeHearStateHolder.updateTelemetry(db, floorDb, passthrough, headsetType, headsetName)
            },
            onAlert = { event ->
                SafeHearStateHolder.addAlert(event)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoringAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForegroundSafe()
                SafeHearStateHolder.setMonitoring(true)
                engine?.start()
            }
        }
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun stopMonitoringAndSelf() {
        engine?.stop()
        SafeHearStateHolder.setMonitoring(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        engine?.stop()
        SafeHearStateHolder.setMonitoring(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SafeHear Ambient Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active ambient sound monitoring notification"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SafeHearService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val settings = SafeHearStateHolder.uiState.value.settings
        val title = if (settings.isArabic) "SafeHear قيد التشغيل" else "SafeHear Active"
        val modeText = if (settings.mode == MonitorMode.CONTINUOUS) {
            if (settings.isArabic) "الوضع المستمر: تمرير الصوت المحيط للسماعة" else "Continuous Mode: Ambient passthrough active"
        } else {
            if (settings.isArabic) "الوضع الذكي: مراقبة الأصوات المهمة محلياً" else "Smart Mode: Monitoring important sounds locally"
        }
        val stopLabel = if (settings.isArabic) "إيقاف فوري" else "Stop"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_safehear_logo)
            .setContentTitle(title)
            .setContentText(modeText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, stopLabel, stopIntent)
            .build()
    }
}
