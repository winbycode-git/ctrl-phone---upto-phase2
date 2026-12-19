package com.probob.ctrlphone.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.domain.commitment.CommitmentCalculator
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.service.commitment.CommitmentNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles daily opt-in commitment reminder alarms using persisted Room & DataStore state.
 * Never auto-enrolls or auto-renews a commitment.
 */
class CommitmentReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DAILY_CHECK) return
        val app = context.applicationContext as? ReplockApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = app.container.preferencesDataStore.getSnapshot()
                if (!prefs.commitmentRemindersEnabled) return@launch

                val repo = app.container.pointEconomyRepository
                val commitment = repo.syncCommitmentProgress()
                val todayKey = PointEconomyCalculator.todayDayKey()

                when (commitment.status) {
                    CommitmentStatus.ACTIVE -> {
                        val pendingMilestone = CommitmentCalculator.nextUnnotifiedMilestone(
                            completedDays = commitment.completedDays,
                            lastMilestoneNotified = commitment.lastMilestoneNotified,
                        )
                        if (pendingMilestone != null && prefs.commitmentMilestoneReminderEnabled) {
                            CommitmentNotificationManager.showMilestoneNotification(
                                context = app,
                                milestoneDay = pendingMilestone,
                                targetDays = commitment.targetDays,
                            )
                            repo.markMilestoneNotified(pendingMilestone)
                        } else if (prefs.commitmentDailyReminderEnabled && commitment.lastActiveDayKey != todayKey) {
                            CommitmentNotificationManager.showDailyProgressReminder(
                                context = app,
                                completedDays = commitment.completedDays,
                                targetDays = commitment.targetDays,
                            )
                        }
                    }
                    CommitmentStatus.COMPLETED -> {
                        if (prefs.commitmentCompletionReminderEnabled &&
                            commitment.lastCompletionNotifiedCycle < commitment.cycleNumber
                        ) {
                            CommitmentNotificationManager.showCompletionNotification(
                                context = app,
                                completedDays = commitment.completedDays,
                                targetDays = commitment.targetDays,
                            )
                            repo.markCompletionNotified(commitment.cycleNumber)
                        } else if (prefs.commitmentRenewalReminderEnabled && commitment.renewalDecision == null) {
                            CommitmentNotificationManager.showRenewalDecisionReminder(app)
                        }
                    }
                    CommitmentStatus.NOT_STARTED,
                    CommitmentStatus.PAUSED,
                    CommitmentStatus.EXITED -> Unit
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_CHECK = "com.probob.ctrlphone.action.COMMITMENT_DAILY_CHECK"
    }
}
