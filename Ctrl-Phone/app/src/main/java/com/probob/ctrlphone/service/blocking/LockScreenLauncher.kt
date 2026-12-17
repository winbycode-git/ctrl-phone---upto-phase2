package com.probob.ctrlphone.service.blocking

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.probob.ctrlphone.R
import com.probob.ctrlphone.ui.lock.LockScreenActivity
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object LockScreenLauncher {

    const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    const val EXTRA_TARGET_APP_NAME = "extra_target_app_name"

    private const val LAUNCH_DEBOUNCE_MS = 650L
    private const val ALERT_CHANNEL_ID = "replock_lock_alerts"
    private const val ALERT_NOTIFICATION_ID = 4102

    private val lastLaunchMs = AtomicLong(0L)
    private val lastPackage = AtomicReference<String?>(null)

    fun launchLockScreen(
        context: Context,
        targetPackage: String,
        targetAppName: String
    ): Boolean {
        if (targetPackage.isBlank() || targetPackage == context.packageName) return false

        val now = System.currentTimeMillis()
        val prevPkg = lastPackage.get()
        val prevTime = lastLaunchMs.get()
        if (prevPkg == targetPackage && now - prevTime in 0L until LAUNCH_DEBOUNCE_MS) {
            return false
        }

        lastPackage.set(targetPackage)
        lastLaunchMs.set(now)

        val intent = createIntent(context, targetPackage, targetAppName)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            postFallbackLockNotification(context, targetPackage, targetAppName, intent)
            false
        }
    }

    fun createIntent(
        context: Context,
        targetPackage: String,
        targetAppName: String
    ): Intent {
        return Intent(context, LockScreenActivity::class.java).apply {
            putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(EXTRA_TARGET_APP_NAME, targetAppName)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
    }

    private fun postFallbackLockNotification(
        context: Context,
        targetPackage: String,
        targetAppName: String,
        lockIntent: Intent
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "REPLOCK App Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts shown when Android restricts direct background lock launch"
        }
        manager.createNotificationChannel(channel)

        val pendingIntent = PendingIntent.getActivity(
            context,
            targetPackage.hashCode(),
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = targetAppName.ifBlank { targetPackage }
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$label is locked by REPLOCK")
            .setContentText("Tap to open REPLOCK lock screen. Enable Accessibility for instant blocking.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { manager.notify(ALERT_NOTIFICATION_ID, notification) }
    }
}
