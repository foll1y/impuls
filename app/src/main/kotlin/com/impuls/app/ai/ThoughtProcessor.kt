package com.impuls.app.ai

import com.impuls.app.data.AiSettings
import com.impuls.app.data.model.CardType
import java.io.File
import java.time.ZonedDateTime

data class ParsedThoughtCard(
    val type: CardType,
    val title: String,
    val body: String = "",
    val checklist: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val remindAtMillis: Long? = null,
)

data class ThoughtParseResult(
    val transcript: String,
    val cards: List<ParsedThoughtCard>,
)

sealed interface ConnectionTestResult {
    data class Success(val message: String) : ConnectionTestResult
    data class Failure(val message: String) : ConnectionTestResult
}

class MissingApiKeyException : IllegalStateException("Не указан Gemini API-ключ в настройках")
class RateLimitException(message: String) : RuntimeException(message)
class TransientNetworkException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
class NonRetryableAiException(message: String) : RuntimeException(message)

interface ThoughtProcessor {
    suspend fun processAudio(
        audioFile: File,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ThoughtParseResult

    suspend fun processText(
        rawText: String,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ThoughtParseResult

    suspend fun processImage(
        imageFile: File,
        caption: String? = null,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ThoughtParseResult

    suspend fun testConnection(settings: AiSettings): ConnectionTestResult

    suspend fun listAvailableModels(settings: AiSettings): Result<List<String>>
}
