package com.impuls.app.ai

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class NanoModelStatus(val labelRu: String) {
    AVAILABLE("Gemini Nano готов на устройстве"),
    DOWNLOADABLE("Доступен для загрузки (AICore)"),
    DOWNLOADING("Загружается через AICore..."),
    UNAVAILABLE("Недоступен (работает быстрый локальный парсер)"),
}

data class NanoStatusInfo(
    val status: NanoModelStatus,
    val detail: String? = null,
)

class GeminiNanoThoughtProcessor {

    suspend fun checkStatus(): NanoStatusInfo = withContext(Dispatchers.IO) {
        try {
            val client = Generation.getClient()
            try {
                val rawStatus = client.checkStatus()
                when (rawStatus) {
                    FeatureStatus.AVAILABLE -> NanoStatusInfo(NanoModelStatus.AVAILABLE)
                    FeatureStatus.DOWNLOADABLE -> NanoStatusInfo(NanoModelStatus.DOWNLOADABLE)
                    FeatureStatus.DOWNLOADING -> NanoStatusInfo(NanoModelStatus.DOWNLOADING)
                    else -> NanoStatusInfo(
                        status = NanoModelStatus.UNAVAILABLE,
                        detail = "AICore status code: $rawStatus",
                    )
                }
            } finally {
                runCatching { client.close() }
            }
        } catch (e: Throwable) {
            NanoStatusInfo(
                status = NanoModelStatus.UNAVAILABLE,
                detail = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "нет деталей"}",
            )
        }
    }

    fun downloadModel(): Flow<String> = flow {
        val client = Generation.getClient()
        try {
            emit("Запускаю загрузку Gemini Nano через AICore...")
            client.download().collect { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted -> {
                        emit("Загрузка началась...")
                    }
                    is DownloadStatus.DownloadProgress -> {
                        val mb = status.totalBytesDownloaded / (1024 * 1024)
                        emit("Скачано: $mb МБ...")
                    }
                    DownloadStatus.DownloadCompleted -> {
                        emit("Gemini Nano загружен и готов!")
                    }
                    is DownloadStatus.DownloadFailed -> {
                        emit("Ошибка загрузки: ${status.e.localizedMessage ?: "попробуй позже"}")
                    }
                }
            }
        } catch (e: Exception) {
            emit("Не удалось скачать: ${e.localizedMessage ?: "проверь AICore"}")
        } finally {
            runCatching { client.close() }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun processText(
        rawText: String,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ThoughtParseResult = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return@withContext ThoughtParseResult(transcript = "", cards = emptyList())
        }

        val nanoResult = runCatching {
            val client = Generation.getClient()
            try {
                if (client.checkStatus() != FeatureStatus.AVAILABLE) {
                    return@runCatching null
                }
                val response = client.generateContent(buildCompactPrompt(trimmed, now))
                val outputText = response.candidates.firstOrNull()?.text?.trim().orEmpty()
                if (outputText.isEmpty()) return@runCatching null
                GeminiResponseParser.parse(outputText)
            } finally {
                runCatching { client.close() }
            }
        }.getOrNull()

        nanoResult ?: LocalThoughtProcessor.parse(trimmed, now)
    }

    private fun buildCompactPrompt(text: String, now: ZonedDateTime): String {
        val nowIso = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        return """
            Разбери текст пользователя на карточки. Верни ТОЛЬКО валидный JSON без пояснений.
            Текущее время: $nowIso
            Формат JSON:
            {"transcript":"...","cards":[{"type":"TASK|IDEA|PLAN|NOTE","title":"короткий заголовок","body":"","checklist":[],"tags":["тег"],"remindAtIso":null}]}
            Текст: $text
        """.trimIndent()
    }
}
