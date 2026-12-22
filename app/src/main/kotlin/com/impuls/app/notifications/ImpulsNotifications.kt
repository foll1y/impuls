package com.impuls.app.notifications

import android.Manifest
import android.app.Notification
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
import com.impuls.app.MainActivity
import com.impuls.app.R
import com.impuls.app.data.model.ImpulsCard

object ImpulsNotifications {
    const val CHANNEL_REMINDERS = "impuls_reminders"
    const val CHANNEL_DIGEST = "impuls_digest"
    const val CHANNEL_SYNC = "impuls_sync"
    const val DIGEST_NOTIFICATION_ID = 900_001
    const val SYNC_NOTIFICATION_ID = 900_002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Напоминания по карточкам",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Напоминания о делах и планах из Impuls"
        }

        val digestChannel = NotificationChannel(
            CHANNEL_DIGEST,
            "Утренний дайджест",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Короткая утренняя сводка активных дел и входящих"
        }

        val syncChannel = NotificationChannel(
            CHANNEL_SYNC,
            "Фоновый разбор мыслей",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Служебное уведомление при обработке очереди мыслей"
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(digestChannel)
        manager.createNotificationChannel(syncChannel)
    }

    fun buildSyncNotification(context: Context): Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("Impuls")
            .setContentText("Разбираю очередь мыслей…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showCardReminder(context: Context, card: ImpulsCard) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_CARD_ID, card.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            card.id.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MARK_DONE
            putExtra(ReminderReceiver.EXTRA_CARD_ID, card.id)
        }
        val donePendingIntent = PendingIntent.getBroadcast(
            context,
            (card.id * 10 + 1).toInt(),
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_SNOOZE_1H
            putExtra(ReminderReceiver.EXTRA_CARD_ID, card.id)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            (card.id * 10 + 2).toInt(),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bodyText = card.body.ifBlank {
            if (card.checklist.isNotEmpty()) {
                card.checklist.take(3).joinToString(" • ") { it.text }
            } else {
                card.type.labelRu
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("${card.type.labelRu}: ${card.title}")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Готово", donePendingIntent)
            .addAction(0, "+1 час", snoozePendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(card.id.toInt(), notification)
        }
    }

    fun showMorningDigest(context: Context, activeCount: Int, inboxCount: Int) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            DIGEST_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val summary = buildString {
            append("Активных карточек: $activeCount")
            if (inboxCount > 0) {
                append(" · Во входящих: $inboxCount")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("Impuls · Доброе утро")
            .setContentText(summary)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(DIGEST_NOTIFICATION_ID, notification)
        }
    }

    fun cancelCardNotification(context: Context, cardId: Long) {
        NotificationManagerCompat.from(context).cancel(cardId.toInt())
    }
}
