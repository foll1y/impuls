package com.impuls.app.work

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.impuls.app.ImpulsApplication
import com.impuls.app.ai.MissingApiKeyException
import com.impuls.app.ai.NonRetryableAiException
import com.impuls.app.ai.RateLimitException
import com.impuls.app.ai.TransientNetworkException
import com.impuls.app.data.local.CaptureDao
import com.impuls.app.data.local.toDomain
import com.impuls.app.data.model.CaptureInputType
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import com.impuls.app.notifications.ImpulsNotifications
import com.impuls.app.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.File
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object CaptureQueueScheduler {
    private const val UNIQUE_WORK_NAME = "impuls_capture_queue_processor"

    fun enqueue(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val builder = OneTimeWorkRequestBuilder<CaptureProcessWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                builder.build(),
            )
    }
}

class CaptureProcessWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            ImpulsNotifications.SYNC_NOTIFICATION_ID,
            ImpulsNotifications.buildSyncNotification(applicationContext),
        )
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as ImpulsApplication
        val captureDao = app.database.captureDao()
        val cardRepository = app.cardRepository
        val processor = app.thoughtProcessor

        // Recover any captures left in PROCESSING after a killed worker/process.
        captureDao.resetStuckProcessingToPending()

        var shouldRetry = false
        var processedCount = 0

        while (true) {
            val pending = captureDao.getPendingCaptures().map { it.toDomain() }
            if (pending.isEmpty()) break

            for (capture in pending) {
                if (processedCount > 0) {
                    delay(1_200)
                }
                processedCount++

                captureDao.updateStatus(capture.id, CaptureStatus.PROCESSING.name, null)

                try {
                    val now = ZonedDateTime.now()
                    val parseResult = when (capture.inputType) {
                        CaptureInputType.AUDIO -> {
                            val path = capture.audioFilePath
                                ?: throw NonRetryableAiException("Путь к аудиофайлу отсутствует")
                            processor.processAudio(File(path), now)
                        }
                        CaptureInputType.TEXT -> {
                            val text = capture.rawText.orEmpty()
                            processor.processText(text, now)
                        }
                        CaptureInputType.IMAGE -> {
                            val path = capture.imageFilePath
                                ?: throw NonRetryableAiException("Путь к изображению отсутствует")
                            processor.processImage(File(path), capture.rawText, now)
                        }
                    }

                    parseResult.cards.forEach { parsed ->
                        val savedCardId = cardRepository.saveCard(
                            ImpulsCard(
                                captureId = capture.id,
                                type = parsed.type,
                                title = parsed.title,
                                body = parsed.body,
                                checklist = parsed.checklist.map { ChecklistItem(text = it) },
                                tags = parsed.tags,
                                remindAtMillis = parsed.remindAtMillis,
                                status = CardStatus.INBOX,
                            ),
                        )
                        parsed.remindAtMillis?.let { remindAt ->
                            ReminderScheduler.scheduleCardReminder(applicationContext, savedCardId, remindAt)
                        }
                    }

                    val savedTranscript = parseResult.transcript.ifBlank { capture.rawText }
                    captureDao.updateTranscriptAndStatus(
                        id = capture.id,
                        rawText = savedTranscript,
                        status = CaptureStatus.DONE.name,
                    )
                } catch (e: CancellationException) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.PENDING.name,
                        errorMessage = null,
                    )
                    throw e
                } catch (e: MissingApiKeyException) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.FAILED.name,
                        errorMessage = e.message,
                    )
                    cleanupOldDoneCaptures(captureDao)
                    return Result.success()
                } catch (e: RateLimitException) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.PENDING.name,
                        errorMessage = e.message,
                    )
                    shouldRetry = true
                } catch (e: TransientNetworkException) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.PENDING.name,
                        errorMessage = e.message,
                    )
                    shouldRetry = true
                } catch (e: NonRetryableAiException) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.FAILED.name,
                        errorMessage = e.message,
                    )
                } catch (e: Exception) {
                    captureDao.updateStatus(
                        id = capture.id,
                        status = CaptureStatus.FAILED.name,
                        errorMessage = e.localizedMessage ?: "Неизвестная ошибка разбора",
                    )
                }
            }

            if (shouldRetry) break
        }

        cleanupOldDoneCaptures(captureDao)
        return if (shouldRetry) Result.retry() else Result.success()
    }

    private suspend fun cleanupOldDoneCaptures(captureDao: CaptureDao) {
        val cutoffMillis = System.currentTimeMillis() - DONE_CAPTURE_TTL_MILLIS
        val oldDone = captureDao.getOldDoneCaptures(cutoffMillis)
        if (oldDone.isEmpty()) return

        oldDone.forEach { entity ->
            entity.audioFilePath?.let { path -> runCatching { File(path).delete() } }
            entity.imageFilePath?.let { path -> runCatching { File(path).delete() } }
        }
        captureDao.deleteOldDoneCaptures(cutoffMillis)
    }

    companion object {
        private const val DONE_CAPTURE_TTL_MILLIS = 14L * 24L * 60L * 60L * 1_000L
    }
}
