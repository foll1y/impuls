package com.impuls.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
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
import com.impuls.app.data.ProcessingMode
import com.impuls.app.data.local.toDomain
import com.impuls.app.data.model.CaptureInputType
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import com.impuls.app.notifications.ReminderScheduler
import kotlinx.coroutines.delay
import java.io.File
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object CaptureQueueScheduler {
    private const val UNIQUE_WORK_NAME = "impuls_capture_queue_processor"

    fun enqueue(context: Context, requiresNetwork: Boolean = true) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (requiresNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED,
            )
            .build()

        val request = OneTimeWorkRequestBuilder<CaptureProcessWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
    }
}

class CaptureProcessWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ImpulsApplication
        val captureDao = app.database.captureDao()
        val cardRepository = app.cardRepository
        val settings = app.settingsRepository.getSettings()
        val isLocalMode = settings.processingMode == ProcessingMode.LOCAL_ONLY

        val pending = captureDao.getPendingCaptures().map { it.toDomain() }
        if (pending.isEmpty()) return Result.success()

        var shouldRetry = false

        pending.forEachIndexed { index, capture ->
            if (!isLocalMode && index > 0) {
                delay(1_200)
            }

            captureDao.updateStatus(capture.id, CaptureStatus.PROCESSING.name, null)

            try {
                val now = ZonedDateTime.now()
                val parseResult = if (isLocalMode) {
                    val text = capture.rawText?.trim().orEmpty()
                    if (text.isEmpty()) {
                        throw NonRetryableAiException(
                            "Аудиофайл записан в облачном режиме — переключись на Gemini API или нажми «В карточку».",
                        )
                    }
                    app.geminiNanoProcessor.processText(text, now)
                } else {
                    when (capture.inputType) {
                        CaptureInputType.AUDIO -> {
                            val path = capture.audioFilePath
                                ?: throw NonRetryableAiException("Путь к аудиофайлу отсутствует")
                            app.thoughtProcessor.processAudio(File(path), now)
                        }
                        CaptureInputType.TEXT -> {
                            val text = capture.rawText.orEmpty()
                            app.thoughtProcessor.processText(text, now)
                        }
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
            } catch (e: MissingApiKeyException) {
                captureDao.updateStatus(
                    id = capture.id,
                    status = CaptureStatus.FAILED.name,
                    errorMessage = e.message,
                )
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

        return if (shouldRetry) Result.retry() else Result.success()
    }
}
