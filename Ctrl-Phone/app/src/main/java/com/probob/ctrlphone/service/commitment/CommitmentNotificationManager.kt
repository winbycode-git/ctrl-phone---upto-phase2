package com.probob.ctrlphone.service.commitment

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.probob.ctrlphone.MainActivity
import com.probob.ctrlphone.R
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.receiver.CommitmentReminderReceiver
import java.util.Calendar

/**
 * Manages optional, user-controlled 30-day commitment notifications:
 * - Daily progress reminder (inexact daily AlarmManager; no exact-alarm permission required)
 * - Milestone celebrations (Day 7, 14, 21)
 * - Cycle completion notification (Day 30 / window ended)
 * - Explicit renewal decision reminder
 */
object CommitmentNotificationManager {

    const val CHANNEL_ID = "replock_commitment_reminders"
    private const val CHANNEL_NAME = "30-Day Commitment Reminders"
    private const val ALARM_REQUEST_CODE = 7001
    private const val NOTIF_ID_DAILY = 7101
    private const val NOTIF_ID_MILESTONE = 7102
    private const val NOTIF_ID_COMPLETE = 7103
    private const val NOTIF_ID_RENEWAL = 7104

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Optional reminders for daily progress, milestones, and 30-day commitment renewal."
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun scheduleOrCancelDailyReminder(context: Context, prefs: UserPreferences) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, CommitmentReminderReceiver::class.java).apply {
            action = CommitmentReminderReceiver.ACTION_DAILY_CHECK
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        if (!prefs.commitmentRemindersEnabled) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val nextTrigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, prefs.commitmentReminderHour.coerceIn(0, 23))
            set(Calendar.MINUTE, prefs.commitmentReminderMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextTrigger.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent,
        )
    }

    fun showDailyProgressReminder(context: Context, completedDays: Int, targetDays: Int) {
        postNotification(
            context = context,
            id = NOTIF_ID_DAILY,
            title = "Keep your 30-day promise",
            body = "Day ${completedDays + 1} of $targetDays is waiting. Complete one quick verified set today.",
        )
    }

    fun showMilestoneNotification(context: Context, milestoneDay: Int, targetDays: Int) {
        postNotification(
            context = context,
            id = NOTIF_ID_MILESTONE,
            title = "Day $milestoneDay milestone reached!",
            body = "You've completed $milestoneDay of $targetDays committed days. Stay steady.",
        )
    }

    fun showCompletionNotification(context: Context, completedDays: Int, targetDays: Int) {
        postNotification(
            context = context,
            id = NOTIF_ID_COMPLETE,
            title = "30-day commitment complete",
            body = "You finished $completedDays/$targetDays days. Open REPLOCK to choose whether to renew.",
        )
    }

    fun showRenewalDecisionReminder(context: Context) {
        postNotification(
            context = context,
            id = NOTIF_ID_RENEWAL,
            title = "Ready for your next 30 days?",
            body = "Your last commitment ended. REPLOCK never auto-renews — choose when you're ready.",
        )
    }

    private fun postNotification(
        context: Context,
        id: Int,
        title: String,
        body: String,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(id, notification)
            }
        } catch (_: SecurityException) {
            // Permission revoked concurrently by the user; fail silently.
        }
    }
}
