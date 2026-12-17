package com.probob.ctrlphone.service.blocking

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.model.BlockerDecision
import com.probob.ctrlphone.domain.model.BlockingMethod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Primary event-driven foreground detector.
 * Observes window state changes only (canRetrieveWindowContent=false) and never reads screen text.
 */
class ReplockAccessibilityService : AccessibilityService() {

    private var serviceScope: CoroutineScope? = null

    @Volatile
    private var cachedPreferences: UserPreferences = UserPreferences()

    @Volatile
    private var cachedSelectedApps: Map<String, String> = emptyMap()

    @Volatile
    private var cachedActiveSessions: Map<String, UnlockSessionEntity> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnectedFlag.set(true)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        serviceScope = scope

        val container = (application as? ReplockApplication)?.container ?: return

        scope.launch {
            container.pointEconomyRepository.expireStaleSessions()
            BlockingGuardianService.syncFromContainer(applicationContext, container)
        }

        scope.launch {
            container.appBlockerRepository.preferencesFlow.collectLatest { prefs ->
                cachedPreferences = prefs
            }
        }

        scope.launch {
            container.appSelectionRepository.observeSelectedApps().collectLatest { apps ->
                cachedSelectedApps = apps.associate { it.packageName to it.appName }
            }
        }

        scope.launch {
            container.pointEconomyRepository.observeActiveUnlockSessions().collectLatest { sessions ->
                cachedActiveSessions = sessions.associateBy { it.packageName }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim()
        if (pkg.isNullOrBlank()) return

        // Ignore transient IME/system overlay packages without clobbering active app tracking
        if (pkg in TRANSIENT_SYSTEM_PACKAGES) return

        currentForegroundPackageRef.set(pkg)

        // Never evaluate or block REPLOCK's own screens
        if (pkg == packageName) return

        val prefs = cachedPreferences
        if (prefs.preferredBlockingMethod == BlockingMethod.USAGE_STATS) {
            // Respect user's explicit preference for Usage Access mode
            return
        }

        val container = (application as? ReplockApplication)?.container ?: return
        val selectedMap = cachedSelectedApps
        if (pkg !in selectedMap) return

        val nowMs = System.currentTimeMillis()
        val session = cachedActiveSessions[pkg]

        val decision = container.appBlockerEngine.evaluateForegroundPackage(
            packageName = pkg,
            preferences = prefs,
            selectedPackages = selectedMap.keys,
            activeSession = session,
            nowMs = nowMs
        )

        when (decision) {
            is BlockerDecision.Block -> {
                val appLabel = selectedMap[pkg] ?: container.appSelectionRepository.resolveAppLabel(pkg)
                LockScreenLauncher.launchLockScreen(
                    context = this,
                    targetPackage = pkg,
                    targetAppName = appLabel
                )
            }
            is BlockerDecision.AllowUnlocked,
            BlockerDecision.Allow -> Unit
        }
    }

    override fun onInterrupt() {
        // No continuous resources held here
    }

    override fun onDestroy() {
        isServiceConnectedFlag.set(false)
        currentForegroundPackageRef.set(null)
        serviceScope?.cancel()
        serviceScope = null
        super.onDestroy()
    }

    companion object {
        private val isServiceConnectedFlag = AtomicReference(false)
        private val currentForegroundPackageRef = AtomicReference<String?>(null)

        private val TRANSIENT_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.android.inputmethod.latin"
        )

        fun isConnected(): Boolean = isServiceConnectedFlag.get()

        fun currentForegroundPackage(): String? = currentForegroundPackageRef.get()
    }
}
