package com.probob.ctrlphone.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import com.probob.ctrlphone.service.commitment.CommitmentNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != QUICK_BOOT_ACTION &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val app = context.applicationContext as? ReplockApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.pointEconomyRepository.ensureInitialized()
                app.container.pointEconomyRepository.expireStaleSessions()
                val prefs = app.container.preferencesDataStore.getSnapshot()
                CommitmentNotificationManager.scheduleOrCancelDailyReminder(app, prefs)
                BlockingGuardianService.syncFromContainer(app, app.container)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val QUICK_BOOT_ACTION = "android.intent.action.QUICKBOOT_POWERON"
    }
}
