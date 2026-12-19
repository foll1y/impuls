package com.impuls.app.ai

import com.impuls.app.data.AiSettings
import com.impuls.app.data.SettingsRepository
import com.impuls.app.data.model.CardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.concurrent.TimeUnit

class GeminiThoughtProcessor(
    private val settingsRepository: SettingsRepository,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
) : ThoughtProcessor {

    override suspend fun processAudio(
        audioFile: File,
        now: ZonedDateTime,
    ): ThoughtParseResult = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            throw NonRetryableAiException("Аудиофайл не найден или пуст")
        }
        val settings = requireConfiguredSettings()
        val encodedAudio = Base64.getEncoder().encodeToString(audioFile.readBytes())
        val prompt = buildSystemPrompt(now)
        val rawModelText = executeWithModelFallback(settings) { model ->
            executeWithThinkingFallback(
                settings = settings.copy(modelName = model),
                primaryPayload = buildGeneratePayload(model, prompt, encodedAudio, null, null, true),
                fallbackPayloadProvider = { buildGeneratePayload(model, prompt, encodedAudio, null, null, false) },
            )
        }
        GeminiResponseParser.parse(rawModelText)
    }

    override suspend fun processText(
        rawText: String,
        now: ZonedDateTime,
    ): ThoughtParseResult = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            throw NonRetryableAiException("Пустой текст для разбора")
        }
        val settings = requireConfiguredSettings()
        val prompt = buildSystemPrompt(now)
        val rawModelText = executeWithModelFallback(settings) { model ->
            executeWithThinkingFallback(
                settings = settings.copy(modelName = model),
                primaryPayload = buildGeneratePayload(model, prompt, null, null, trimmed, true),
                fallbackPayloadProvider = { buildGeneratePayload(model, prompt, null, null, trimmed, false) },
            )
        }
        GeminiResponseParser.parse(rawModelText)
    }

    override suspend fun processImage(
        imageFile: File,
        caption: String?,
        now: ZonedDateTime,
    ): ThoughtParseResult = withContext(Dispatchers.IO) {
        if (!imageFile.exists() || imageFile.length() == 0L) {
            throw NonRetryableAiException("Файл изображения не найден или пуст")
        }
        val settings = requireConfiguredSettings()
        val encodedImage = Base64.getEncoder().encodeToString(imageFile.readBytes())
        val prompt = buildImageSystemPrompt(now)
        val trimmedCaption = caption?.trim()?.takeIf { it.isNotEmpty() }
        val rawModelText = executeWithModelFallback(settings) { model ->
            executeWithThinkingFallback(
                settings = settings.copy(modelName = model),
                primaryPayload = buildGeneratePayload(model, prompt, null, encodedImage, trimmedCaption, true),
                fallbackPayloadProvider = {
                    buildGeneratePayload(model, prompt, null, encodedImage, trimmedCaption, false)
                },
            )
        }
        GeminiResponseParser.parse(rawModelText)
    }

    private fun executeWithModelFallback(
        settings: AiSettings,
        runForModel: (String) -> String,
    ): String {
        val candidates = buildList {
            add(settings.modelName)
            val pool = settings.cachedModels.ifEmpty { AiSettings.PRESET_MODELS }
            pool.filter { it != settings.modelName && it.contains("flash", ignoreCase = true) }
                .take(2)
                .forEach { add(it) }
        }.distinct()

        var lastError: RuntimeException? = null
        for (model in candidates) {
            try {
                return runForModel(model)
            } catch (e: RateLimitException) {
                lastError = e
            } catch (e: TransientNetworkException) {
                lastError = e
            } catch (e: NonRetryableAiException) {
                if (e.message.orEmpty().contains("404") && candidates.size > 1) {
                    lastError = e
                } else {
                    throw e
                }
            }
        }
        throw lastError ?: TransientNetworkException("Не удалось связаться с Gemini API")
    }

    override suspend fun listAvailableModels(settings: AiSettings): Result<List<String>> =
        withContext(Dispatchers.IO) {
            if (!settings.isConfigured) {
                return@withContext Result.failure(IllegalArgumentException("Введи API-ключ"))
            }
            val url = "${settings.normalizedBaseUrl}/v1beta/models?pageSize=100"
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", settings.apiKey.trim())
                .get()
                .build()

            runCatching {
                client.newCall(request).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw mapHttpError(res.code, body, settings.modelName)
                    }
                    val root = json.parseToJsonElement(body).jsonObject
                    val modelsArray = root["models"]?.jsonArray ?: JsonArray(emptyList())
                    modelsArray.mapNotNull { elem ->
                        val obj = elem.jsonObject
                        val methods = obj["supportedGenerationMethods"]?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.content }
                            .orEmpty()
                        if (!methods.contains("generateContent")) return@mapNotNull null
                        val name = obj["name"]?.jsonPrimitive?.content
                            ?.removePrefix("models/")
                            ?.trim()
                            .orEmpty()
                        if (!name.startsWith("gemini-")) return@mapNotNull null
                        if (name.contains("embedding") || name.contains("tts") || name.contains("image")) {
                            return@mapNotNull null
                        }
                        name
                    }.distinct().sortedWith(
                        compareByDescending<String> { it.contains("flash-lite") }
                            .thenByDescending { it.contains("flash") }
                            .thenByDescending { it },
                    )
                }
            }
        }

    private fun executeWithThinkingFallback(
        settings: AiSettings,
        primaryPayload: JsonObject,
        fallbackPayloadProvider: () -> JsonObject,
    ): String {
        return try {
            executeGenerateContent(settings, primaryPayload)
        } catch (e: NonRetryableAiException) {
            val msg = e.message.orEmpty().lowercase()
            if (msg.contains("thinking") || msg.contains("budget") || msg.contains("level")) {
                executeGenerateContent(settings, fallbackPayloadProvider())
            } else {
                throw e
            }
        }
    }

    override suspend fun testConnection(settings: AiSettings): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            if (!settings.isConfigured) {
                return@withContext ConnectionTestResult.Failure("Введи Gemini API-ключ")
            }
            val payload = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", "Ответь одним словом: ОК") })
                                    },
                                )
                            },
                        )
                    },
                )
            }
            try {
                val reply = executeGenerateContent(settings, payload)
                ConnectionTestResult.Success(
                    "Подключено (${settings.modelName}): ${reply.trim().take(40)}",
                )
            } catch (e: Exception) {
                ConnectionTestResult.Failure(e.message ?: "Ошибка подключения")
            }
        }

    private suspend fun requireConfiguredSettings(): AiSettings {
        val settings = settingsRepository.getSettings()
        if (!settings.isConfigured) {
            throw MissingApiKeyException()
        }
        return settings
    }

    private fun executeGenerateContent(
        settings: AiSettings,
        payload: JsonObject,
    ): String {
        val url = "${settings.normalizedBaseUrl}/v1beta/models/${settings.modelName}:generateContent"
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", settings.apiKey.trim())
            .header("Content-Type", "application/json")
            .post(body)
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw TransientNetworkException("Нет стабильной связи с сервером: ${e.localizedMessage}", e)
        }

        response.use { res ->
            val responseBody = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw mapHttpError(res.code, responseBody, settings.modelName)
            }
            return extractCandidateText(responseBody)
        }
    }

    private fun extractCandidateText(responseBody: String): String {
        val root = json.parseToJsonElement(responseBody).jsonObject
        val candidates = root["candidates"]?.jsonArray
            ?: throw NonRetryableAiException("Модель вернула пустой ответ")
        val first = candidates.firstOrNull()?.jsonObject
            ?: throw NonRetryableAiException("Модель не вернула кандидатов")
        val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray
            ?: throw NonRetryableAiException("В ответе модели нет текста")
        val text = parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
            .joinToString("\n")
            .trim()
        if (text.isEmpty()) {
            throw NonRetryableAiException("Пустой текст ответа от модели")
        }
        return text
    }

    private fun mapHttpError(code: Int, body: String, modelName: String): RuntimeException {
        val lower = body.lowercase()
        return when {
            code == 429 -> RateLimitException(
                "Лимит Free Tier (429) — запись повторится автоматически через минуту",
            )
            code in 500..599 -> TransientNetworkException(
                "Сервер Gemini временно недоступен ($code), повторим позже",
            )
            lower.contains("user location is not supported") -> NonRetryableAiException(
                "Регион не поддерживается Google API. Включи VPN или укажи свой Base URL прокси в настройках.",
            )
            code == 401 || code == 403 || lower.contains("api key not valid") -> NonRetryableAiException(
                "Неверный API-ключ или нет доступа ($code). Проверь ключ в настройках.",
            )
            code == 404 -> NonRetryableAiException(
                "Модель «$modelName» не найдена (404). Выбери другую модель в настройках.",
            )
            else -> NonRetryableAiException(
                "Ошибка Gemini API ($code): ${extractErrorMessage(body)}",
            )
        }
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            json.parseToJsonElement(body)
                .jsonObject["error"]
                ?.jsonObject?.get("message")
                ?.jsonPrimitive?.content
                ?.take(160)
        }.getOrNull() ?: body.take(160)
    }

    private fun buildSystemPrompt(now: ZonedDateTime): String {
        val nowIso = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        return """
            Ты — личный ассистент приложения Impuls для человека с СДВГ.
            Твоя задача: разобрать сумбурный голосовой или текстовый поток мыслей пользователя на отдельные чёткие карточки.
            Текущие дата и время пользователя: $nowIso.

            Правила:
            1. Если пользователь упомянул несколько разных тем/дел/идей в одной записи — раздели их на несколько отдельных карточек в массиве cards.
            2. Для каждой карточки выбери type строго из: TASK (дело/покупка/действие), IDEA (идея/инсайт/проект), PLAN (встреча/событие/план с датой), NOTE (просто заметка/мысль).
            3. title — короткий, ёмкий заголовок (3–8 слов), чтобы схватывать суть глазами за 1 секунду.
            4. body — дополнительные детали, если есть; иначе пустая строка.
            5. checklist — если пользователь перечислил несколько подпунктов/покупок, вынеси их в массив строк checklist; иначе пустой массив.
            6. tags — 1–3 коротких тега на русском в нижнем регистре без символа # (например: "покупки", "дом", "проекты", "здоровье").
            7. remindAtIso — если упомянуто время или дата ("завтра утром", "во вторник в 15:00", "через час"), вычисли точную дату/время в формате ISO-8601 с часовым поясом пользователя (если время суток не уточнено: "утром" = 10:00, "днём" = 14:00, "вечером" = 19:00). Если даты нет — верни null.
            8. transcript — полная аккуратная расшифровка исходной речи (или исходный текст).
            Отвечай строго валидным JSON по схеме.
        """.trimIndent()
    }

    private fun buildImageSystemPrompt(now: ZonedDateTime): String {
        val nowIso = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        return """
            Ты — личный ассистент приложения Impuls для человека с СДВГ.
            Пользователь прислал фото или скриншот (записка, пост из мессенджера, объявление, список, билет, визитка и т.д.).
            Извлеки суть изображения и преврати её в 1 или несколько чётких карточек.
            Текущие дата и время пользователя: $nowIso.

            Правила:
            1. Выбери type строго из: TASK, IDEA, PLAN, NOTE.
            2. title — короткий ёмкий заголовок (3–8 слов).
            3. body — важные детали, ссылки, адреса, телефоны или текст с изображения.
            4. checklist — если на фото/скриншоте есть список пунктов/покупок/шагов, вынеси их в массив checklist.
            5. tags — 1–3 коротких тега на русском в нижнем регистре без #.
            6. remindAtIso — если на изображении есть конкретная дата/время события или дедлайна, верни её в ISO-8601 с часовым поясом пользователя; иначе null.
            7. transcript — краткое описание содержимого картинки.
            Отвечай строго валидным JSON по схеме.
        """.trimIndent()
    }

    private fun buildGeneratePayload(
        modelName: String,
        prompt: String,
        audioBase64: String?,
        imageBase64: String?,
        rawText: String?,
        includeThinkingConfig: Boolean,
    ): JsonObject = buildJsonObject {
        put(
            "contents",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", prompt) })
                                if (audioBase64 != null) {
                                    add(
                                        buildJsonObject {
                                            put(
                                                "inline_data",
                                                buildJsonObject {
                                                    put("mime_type", "audio/aac")
                                                    put("data", audioBase64)
                                                },
                                            )
                                        },
                                    )
                                }
                                if (imageBase64 != null) {
                                    add(
                                        buildJsonObject {
                                            put(
                                                "inline_data",
                                                buildJsonObject {
                                                    put("mime_type", "image/jpeg")
                                                    put("data", imageBase64)
                                                },
                                            )
                                        },
                                    )
                                }
                                if (rawText != null) {
                                    add(
                                        buildJsonObject {
                                            put("text", "Комментарий / текст пользователя:\n$rawText")
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            },
        )
        put(
            "generationConfig",
            buildJsonObject {
                put("temperature", 0.1)
                put("maxOutputTokens", 1024)
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema())
                if (includeThinkingConfig) {
                    val lowerModel = modelName.lowercase()
                    when {
                        lowerModel.startsWith("gemini-2.5") -> {
                            put(
                                "thinkingConfig",
                                buildJsonObject { put("thinkingBudget", 0) },
                            )
                        }
                        lowerModel.startsWith("gemini-3") || lowerModel.startsWith("gemini-4") -> {
                            put(
                                "thinkingConfig",
                                buildJsonObject { put("thinkingLevel", "MINIMAL") },
                            )
                        }
                    }
                }
            },
        )
    }

    private fun responseSchema(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        put(
            "properties",
            buildJsonObject {
                put("transcript", buildJsonObject { put("type", "STRING") })
                put(
                    "cards",
                    buildJsonObject {
                        put("type", "ARRAY")
                        put(
                            "items",
                            buildJsonObject {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    buildJsonObject {
                                        put(
                                            "type",
                                            buildJsonObject {
                                                put("type", "STRING")
                                                put(
                                                    "enum",
                                                    JsonArray(
                                                        listOf("TASK", "IDEA", "PLAN", "NOTE").map {
                                                            JsonPrimitive(it)
                                                        },
                                                    ),
                                                )
                                            },
                                        )
                                        put("title", buildJsonObject { put("type", "STRING") })
                                        put("body", buildJsonObject { put("type", "STRING") })
                                        put(
                                            "checklist",
                                            buildJsonObject {
                                                put("type", "ARRAY")
                                                put("items", buildJsonObject { put("type", "STRING") })
                                            },
                                        )
                                        put(
                                            "tags",
                                            buildJsonObject {
                                                put("type", "ARRAY")
                                                put("items", buildJsonObject { put("type", "STRING") })
                                            },
                                        )
                                        put(
                                            "remindAtIso",
                                            buildJsonObject {
                                                put("type", "STRING")
                                                put("nullable", true)
                                            },
                                        )
                                    },
                                )
                                put(
                                    "required",
                                    JsonArray(listOf("type", "title").map { JsonPrimitive(it) }),
                                )
                            },
                        )
                    },
                )
            },
        )
        put("required", JsonArray(listOf("transcript", "cards").map { JsonPrimitive(it) }))
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class GeminiParsedPayloadDto(
    val transcript: String = "",
    val cards: List<GeminiParsedCardDto> = emptyList(),
)

@Serializable
private data class GeminiParsedCardDto(
    val type: String = "NOTE",
    val title: String = "",
    val body: String = "",
    val checklist: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val remindAtIso: String? = null,
)

object GeminiResponseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawOutput: String): ThoughtParseResult {
        val cleaned = rawOutput
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val dto = runCatching {
            json.decodeFromString<GeminiParsedPayloadDto>(cleaned)
        }.getOrElse { err ->
            throw NonRetryableAiException("Не удалось разобрать JSON ответа ИИ: ${err.localizedMessage}")
        }

        val parsedCards = dto.cards.mapNotNull { item ->
            val title = item.title.trim()
            if (title.isEmpty()) return@mapNotNull null

            val cardType = runCatching { CardType.valueOf(item.type.trim().uppercase()) }
                .getOrDefault(CardType.NOTE)

            val remindAtMillis = item.remindAtIso
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                ?.let { iso ->
                    runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
                        .recoverCatching { ZonedDateTime.parse(iso).toInstant().toEpochMilli() }
                        .getOrNull()
                }

            ParsedThoughtCard(
                type = cardType,
                title = title,
                body = item.body.trim(),
                checklist = item.checklist.map { it.trim() }.filter { it.isNotEmpty() },
                tags = item.tags
                    .map { it.trim().removePrefix("#").lowercase() }
                    .filter { it.isNotEmpty() }
                    .distinct(),
                remindAtMillis = remindAtMillis,
            )
        }

        if (parsedCards.isEmpty()) {
            val fallbackTitle = dto.transcript.trim().take(80).ifEmpty { "Новая заметка" }
            return ThoughtParseResult(
                transcript = dto.transcript.trim(),
                cards = listOf(
                    ParsedThoughtCard(
                        type = CardType.NOTE,
                        title = fallbackTitle,
                        body = dto.transcript.trim(),
                    ),
                ),
            )
        }

        return ThoughtParseResult(
            transcript = dto.transcript.trim(),
            cards = parsedCards,
        )
    }
}
