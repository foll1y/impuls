package com.impuls.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.impuls.app.ImpulsApplication
import com.impuls.app.data.model.CardStatus
import com.impuls.app.notifications.ImpulsNotifications
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object MorningDigestScheduler {
    private const val UNIQUE_DIGEST_WORK = "impuls_morning_digest"

    fun updateSchedule(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        preserveExisting: Boolean = false,
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_DIGEST_WORK)
            return
        }

        val delayMillis = computeInitialDelayMillis(
            now = ZonedDateTime.now(),
            targetHour = hour,
            targetMinute = minute,
        )

        val request = PeriodicWorkRequestBuilder<MorningDigestWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        val policy = if (preserveExisting) {
            ExistingPeriodicWorkPolicy.KEEP
        } else {
            ExistingPeriodicWorkPolicy.UPDATE
        }

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_DIGEST_WORK,
            policy,
            request,
        )
    }

    fun computeInitialDelayMillis(
        now: ZonedDateTime,
        targetHour: Int,
        targetMinute: Int,
    ): Long {
        var next = now
            .withHour(targetHour.coerceIn(0, 23))
            .withMinute(targetMinute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        return Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
    }
}

class MorningDigestWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ImpulsApplication
        val cards = app.cardRepository.observeCards().first()
        val inboxCount = cards.count { it.status == CardStatus.INBOX }
        val activeCount = cards.count { it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE }

        if (activeCount > 0) {
            ImpulsNotifications.showMorningDigest(
                context = applicationContext,
                activeCount = activeCount,
                inboxCount = inboxCount,
            )
        }
        return Result.success()
    }
}
