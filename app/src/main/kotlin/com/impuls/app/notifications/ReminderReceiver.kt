package com.impuls.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.impuls.app.ImpulsApplication
import com.impuls.app.data.model.CardStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val cardId = intent.getLongExtra(EXTRA_CARD_ID, -1L)
        if (cardId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as ImpulsApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE_REMINDER -> {
                        val card = app.cardRepository.getCard(cardId)
                        if (card != null && card.status != CardStatus.DONE && card.status != CardStatus.ARCHIVED) {
                            ImpulsNotifications.showCardReminder(context, card)
                        }
                    }
                    ACTION_MARK_DONE -> {
                        app.cardRepository.updateStatus(cardId, CardStatus.DONE)
                        ReminderScheduler.cancelCardReminder(context, cardId)
                        ImpulsNotifications.cancelCardNotification(context, cardId)
                    }
                    ACTION_SNOOZE_1H -> {
                        val card = app.cardRepository.getCard(cardId)
                        if (card != null) {
                            val nextTime = System.currentTimeMillis() + ONE_HOUR_MILLIS
                            app.cardRepository.saveCard(card.copy(remindAtMillis = nextTime))
                            ReminderScheduler.scheduleCardReminder(context, cardId, nextTime)
                        }
                        ImpulsNotifications.cancelCardNotification(context, cardId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.impuls.app.ACTION_FIRE_REMINDER"
        const val ACTION_MARK_DONE = "com.impuls.app.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_1H = "com.impuls.app.ACTION_SNOOZE_1H"
        const val EXTRA_CARD_ID = "extra_card_id"
        private const val ONE_HOUR_MILLIS = 60L * 60L * 1_000L
    }
}
