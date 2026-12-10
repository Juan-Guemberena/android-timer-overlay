package com.timeroverlay.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.timeroverlay.app.MainActivity
import com.timeroverlay.app.R
import com.timeroverlay.app.data.AppTimerState
import com.timeroverlay.app.data.TimerRepository
import com.timeroverlay.app.data.timerDataStore
import com.timeroverlay.app.overlay.OverlayController
import com.timeroverlay.app.usage.TimerFormatter
import com.timeroverlay.app.usage.UsageSnapshot
import com.timeroverlay.app.usage.UsageTracker
import com.timeroverlay.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var repository: TimerRepository
    private lateinit var usageTracker: UsageTracker
    private lateinit var overlayController: OverlayController

    @Volatile
    private var currentState: AppTimerState = AppTimerState()

    private var pollingJob: Job? = null
    private var isScreenReceiverRegistered: Boolean = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    stopPollingAndHideOverlay()
                }
                Intent.ACTION_SCREEN_ON -> {
                    startPollingLoop(forceFullSync = true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = TimerRepository(applicationContext.timerDataStore)
        usageTracker = UsageTracker(applicationContext)
        overlayController = OverlayController(applicationContext)

        createNotificationChannel()
        startForegroundCompat()
        registerScreenReceiver()

        _isRunning.value = true

        serviceScope.launch {
            repository.state.collect { newState ->
                currentState = newState
                overlayController.updateSettings(newState.overlaySettings)
                if (!newState.isServiceEnabled) {
                    stopSelf()
                }
            }
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (powerManager.isInteractive) {
            overlayController.attach(currentState.overlaySettings)
            startPollingLoop(forceFullSync = true)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                repository.setServiceEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        if (!PermissionHelper.checkAll(this).canRunOverlayService) {
            serviceScope.launch {
                repository.setServiceEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopPollingAndHideOverlay()
        overlayController.detach()
        unregisterScreenReceiver()
        _isRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startPollingLoop(forceFullSync: Boolean) {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            if (!PermissionHelper.checkAll(this@TimerForegroundService).canRunOverlayService) {
                overlayController.hide()
                return@launch
            }

            overlayController.attach(currentState.overlaySettings)

            var snapshot = if (forceFullSync) {
                usageTracker.fullSync()
            } else {
                usageTracker.pollIncremental()
            }
            handleSnapshot(snapshot)

            while (isActive) {
                delay(POLL_INTERVAL_MS)
                if (!PermissionHelper.checkAll(this@TimerForegroundService).canRunOverlayService) {
                    overlayController.hide()
                    continue
                }
                snapshot = usageTracker.pollIncremental()
                handleSnapshot(snapshot)
            }
        }
    }

    private fun handleSnapshot(snapshot: UsageSnapshot) {
        _latestUsageMillis.value = snapshot.usedTodayMillisByPackage

        val state = currentState
        val fgPackage = snapshot.currentForegroundPackage
        val dailyLimitSeconds = if (fgPackage != null) state.trackedApps[fgPackage] else null

        if (fgPackage != null && dailyLimitSeconds != null) {
            val usedSeconds = snapshot.usedTodayMillis(fgPackage) / 1000L
            val remainingSeconds = dailyLimitSeconds - usedSeconds
            val formatted = TimerFormatter.formatRemaining(
                remainingSeconds = remainingSeconds,
                overtimeBehavior = state.overlaySettings.overtimeBehavior
            )
            overlayController.showTimer(formatted, state.overlaySettings)
        } else {
            overlayController.hide()
        }
    }

    private fun stopPollingAndHideOverlay() {
        pollingJob?.cancel()
        pollingJob = null
        overlayController.hide()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.deleteNotificationChannel(LEGACY_NOTIFICATION_CHANNEL_ID)
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TimerForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text_idle))
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                0,
                getString(R.string.notification_action_stop),
                stopPendingIntent
            )
            .build()
    }

    private fun registerScreenReceiver() {
        if (isScreenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!isScreenReceiverRegistered) return
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: IllegalArgumentException) {
        }
        isScreenReceiverRegistered = false
    }

    companion object {
        private const val LEGACY_NOTIFICATION_CHANNEL_ID = "timer_overlay_service_channel"
        const val NOTIFICATION_CHANNEL_ID = "timer_overlay_service_channel_v2"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 1_000L
        const val ACTION_STOP = "com.timeroverlay.app.action.STOP_TIMER_SERVICE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _latestUsageMillis = MutableStateFlow<Map<String, Long>>(emptyMap())
        val latestUsageMillis: StateFlow<Map<String, Long>> = _latestUsageMillis.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, TimerForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TimerForegroundService::class.java))
        }
    }
}
