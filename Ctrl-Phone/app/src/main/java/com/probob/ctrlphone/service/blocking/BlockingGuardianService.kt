package com.probob.ctrlphone.service.blocking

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
import androidx.core.content.ContextCompat
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.MainActivity
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.R
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.model.BlockerDecision
import com.probob.ctrlphone.domain.model.GuardHealth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lifecycle-aware foreground guardian that:
 * 1) Watches screen-off / screen-on events to avoid battery drain while screen is off.
 * 2) Enforces exact unlock-session expiration and re-locks the foreground restricted app.
 * 3) Runs the UsageStats fallback detector ONLY when Accessibility is unavailable and screen is ON.
 */
class BlockingGuardianService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var stateCollectorJob: Job? = null
    private var expiryWatchdogJob: Job? = null
    private var fallbackMonitorJob: Job? = null
    private var screenReceiverRegistered = false

    @Volatile
    private var isScreenInteractive: Boolean = true

    @Volatile
    private var currentPreferences: UserPreferences = UserPreferences()

    @Volatile
    private var selectedAppsMap: Map<String, String> = emptyMap()

    @Volatile
    private var activeSessions: List<UnlockSessionEntity> = emptyList()

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    stopFallbackMonitor()
                    expiryWatchdogJob?.cancel()
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    serviceScope.launch {
                        handleWakeOrUnlock()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildStatusNotification(
            title = "REPLOCK Guard Active",
            subtitle = "Protecting your selected apps"
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        observeGuardianState()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unregisterScreenReceiver()
        stateCollectorJob?.cancel()
        expiryWatchdogJob?.cancel()
        fallbackMonitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeGuardianState() {
        if (stateCollectorJob?.isActive == true) return
        val container = (application as? ReplockApplication)?.container ?: run {
            stopSelf()
            return
        }

        stateCollectorJob = serviceScope.launch {
            combine(
                container.appBlockerRepository.preferencesFlow,
                container.appSelectionRepository.observeSelectedApps(),
                container.pointEconomyRepository.observeActiveUnlockSessions()
            ) { prefs, apps, sessions ->
                Triple(prefs, apps, sessions)
            }.collect { (prefs, apps, sessions) ->
                currentPreferences = prefs
                selectedAppsMap = apps.associate { it.packageName to it.appName }
                activeSessions = sessions

                val nowMs = System.currentTimeMillis()
                val permissions = container.permissionChecker.getStatusSnapshot()
                val health = container.appBlockerEngine.computeGuardHealth(
                    preferences = prefs,
                    selectedCount = apps.size,
                    permissions = permissions,
                    nowMs = nowMs
                )

                when (health) {
                    GuardHealth.READY_ACCESSIBILITY -> {
                        stopFallbackMonitor()
                        updateNotificationForActiveSessions(apps.size, sessions, nowMs, "Instant Guard")
                        scheduleNextSessionExpiry(sessions)
                    }
                    GuardHealth.READY_USAGE_FALLBACK -> {
                        updateNotificationForActiveSessions(apps.size, sessions, nowMs, "Usage Access")
                        scheduleNextSessionExpiry(sessions)
                        if (isScreenInteractive) {
                            startFallbackMonitor()
                        } else {
                            stopFallbackMonitor()
                        }
                    }
                    GuardHealth.EMERGENCY_PAUSED -> {
                        stopFallbackMonitor()
                        expiryWatchdogJob?.cancel()
                        val pauseUntil = prefs.emergencyPauseUntilEpochMs
                        if (pauseUntil != null && pauseUntil > nowMs) {
                            updatePausedNotification(pauseUntil - nowMs)
                            scheduleEmergencyPauseResume(pauseUntil)
                        } else {
                            stopSelf()
                        }
                    }
                    GuardHealth.DISABLED,
                    GuardHealth.NO_APPS_SELECTED,
                    GuardHealth.PERMISSIONS_MISSING -> {
                        stopFallbackMonitor()
                        expiryWatchdogJob?.cancel()
                        stopSelf()
                    }
                }
            }
        }
    }

    private suspend fun handleWakeOrUnlock() {
        val container = (application as? ReplockApplication)?.container ?: return
        container.pointEconomyRepository.expireStaleSessions()

        val nowMs = System.currentTimeMillis()
        val permissions = container.permissionChecker.getStatusSnapshot()
        val health = container.appBlockerEngine.computeGuardHealth(
            preferences = currentPreferences,
            selectedCount = selectedAppsMap.size,
            permissions = permissions,
            nowMs = nowMs
        )

        if (health == GuardHealth.READY_USAGE_FALLBACK && isScreenInteractive) {
            startFallbackMonitor()
        }

        scheduleNextSessionExpiry(container.pointEconomyRepository.getActiveSessionsSync())
        evaluateActiveForegroundApp(container)
    }

    private fun scheduleNextSessionExpiry(sessions: List<UnlockSessionEntity>) {
        expiryWatchdogJob?.cancel()
        if (!isScreenInteractive) return

        val nowMs = System.currentTimeMillis()
        val nextExpiring = sessions
            .filter { it.expiresAtEpochMs > nowMs }
            .minByOrNull { it.expiresAtEpochMs } ?: return

        val waitMs = (nextExpiring.expiresAtEpochMs - nowMs + 150L).coerceAtLeast(150L)
        expiryWatchdogJob = serviceScope.launch {
            delay(waitMs)
            val container = (application as? ReplockApplication)?.container ?: return@launch
            container.pointEconomyRepository.expireStaleSessions()
            evaluateActiveForegroundApp(container)
            scheduleNextSessionExpiry(container.pointEconomyRepository.getActiveSessionsSync())
        }
    }

    private fun scheduleEmergencyPauseResume(pauseUntilMs: Long) {
        expiryWatchdogJob?.cancel()
        val waitMs = (pauseUntilMs - System.currentTimeMillis() + 150L).coerceAtLeast(150L)
        expiryWatchdogJob = serviceScope.launch {
            delay(waitMs)
            val container = (application as? ReplockApplication)?.container ?: return@launch
            container.appBlockerRepository.clearEmergencyPause()
            handleWakeOrUnlock()
        }
    }

    private fun updatePausedNotification(remainingMs: Long) {
        val remainingMin = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                buildStatusNotification(
                    title = "REPLOCK Emergency Pause",
                    subtitle = "Guard resumes automatically in ${remainingMin}m"
                )
            )
        }
    }

    private fun startFallbackMonitor() {
        if (fallbackMonitorJob?.isActive == true) return
        val container = (application as? ReplockApplication)?.container ?: return

        fallbackMonitorJob = serviceScope.launch {
            while (isActive && isScreenInteractive) {
                evaluateWithUsageStats(container)
                delay(FALLBACK_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopFallbackMonitor() {
        fallbackMonitorJob?.cancel()
        fallbackMonitorJob = null
    }

    private suspend fun evaluateActiveForegroundApp(container: AppContainer) {
        if (!isScreenInteractive) return
        val pkg = ReplockAccessibilityService.currentForegroundPackage()
            ?: if (container.permissionChecker.isUsageStatsPermissionGranted()) {
                container.usageStatsDetector.detectCurrentForegroundPackage()
            } else {
                null
            }
        if (pkg.isNullOrBlank()) return
        evaluateAndEnforcePackage(container, pkg)
    }

    private suspend fun evaluateWithUsageStats(container: AppContainer) {
        if (!isScreenInteractive) return
        val pkg = container.usageStatsDetector.detectCurrentForegroundPackage() ?: return
        evaluateAndEnforcePackage(container, pkg)
    }

    private suspend fun evaluateAndEnforcePackage(container: AppContainer, packageName: String) {
        val selectedMap = selectedAppsMap
        if (packageName !in selectedMap) return

        val nowMs = System.currentTimeMillis()
        val activeSession = container.pointEconomyRepository.getActiveSessionForPackage(packageName)
        val decision = container.appBlockerEngine.evaluateForegroundPackage(
            packageName = packageName,
            preferences = currentPreferences,
            selectedPackages = selectedMap.keys,
            activeSession = activeSession,
            nowMs = nowMs
        )

        if (decision is BlockerDecision.Block) {
            val label = selectedMap[packageName] ?: container.appSelectionRepository.resolveAppLabel(packageName)
            LockScreenLauncher.launchLockScreen(
                context = this,
                targetPackage = packageName,
                targetAppName = label
            )
        }
    }

    private fun updateNotificationForActiveSessions(
        selectedCount: Int,
        sessions: List<UnlockSessionEntity>,
        nowMs: Long,
        modeLabel: String
    ) {
        val activeCount = sessions.count { it.expiresAtEpochMs > nowMs }
        val subtitle = if (activeCount > 0) {
            "$modeLabel · $activeCount app unlocked"
        } else {
            "$modeLabel · Guarding $selectedCount app${if (selectedCount == 1) "" else "s"}"
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                buildStatusNotification(
                    title = "REPLOCK Guard Active",
                    subtitle = subtitle
                )
            )
        }
    }

    private fun buildStatusNotification(title: String, subtitle: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "REPLOCK App Guard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status for REPLOCK app blocking and unlock countdowns"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    companion object {
        private const val CHANNEL_ID = "replock_guard"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.probob.ctrlphone.action.START_GUARD"
        private const val ACTION_STOP = "com.probob.ctrlphone.action.STOP_GUARD"
        private const val FALLBACK_POLL_INTERVAL_MS = 1000L

        suspend fun syncFromContainer(context: Context, container: AppContainer) {
            val prefs = container.appBlockerRepository.getPreferencesSnapshot()
            val selectedCount = container.appSelectionRepository.getSelectedPackageNames().size
            val permissions = container.permissionChecker.getStatusSnapshot()
            val shouldRun = container.appBlockerEngine.shouldRunGuardianService(
                preferences = prefs,
                selectedCount = selectedCount,
                permissions = permissions,
                nowMs = System.currentTimeMillis()
            )
            syncServiceState(context, shouldRun)
        }

        fun syncServiceState(context: Context, shouldRun: Boolean) {
            val appContext = context.applicationContext
            if (shouldRun) {
                val startIntent = Intent(appContext, BlockingGuardianService::class.java).apply {
                    action = ACTION_START
                }
                runCatching {
                    ContextCompat.startForegroundService(appContext, startIntent)
                }
            } else {
                val stopIntent = Intent(appContext, BlockingGuardianService::class.java).apply {
                    action = ACTION_STOP
                }
                runCatching {
                    appContext.stopService(stopIntent)
                }
            }
        }
    }
}
