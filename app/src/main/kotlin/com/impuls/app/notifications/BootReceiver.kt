package com.impuls.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.impuls.app.ImpulsApplication
import com.impuls.app.work.MorningDigestScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as ImpulsApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val upcoming = app.cardRepository.getUpcomingReminders()
                upcoming.forEach { card ->
                    card.remindAtMillis?.let { remindAt ->
                        ReminderScheduler.scheduleCardReminder(context, card.id, remindAt)
                    }
                }

                val settings = app.settingsRepository.getSettings()
                MorningDigestScheduler.updateSchedule(
                    context = context,
                    enabled = settings.digestEnabled,
                    hour = settings.digestHour,
                    minute = settings.digestMinute,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
