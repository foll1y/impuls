package com.impuls.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "impuls_settings")

enum class AccentTheme(val labelRu: String) {
    DYNAMIC("Pixel"),
    SAGE("Шалфей"),
    LAVENDER("Лаванда"),
    TERRACOTTA("Терракота"),
    OCEAN("Океан"),
}

enum class ProcessingMode(val labelRu: String) {
    GEMINI_API("Gemini API"),
    LOCAL_FAST("Быстрый локальный"),
}

data class AiSettings(
    val apiKey: String = "",
    val modelName: String = DEFAULT_MODEL,
    val baseUrl: String = DEFAULT_BASE_URL,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 9,
    val digestMinute: Int = 0,
    val amoledDark: Boolean = false,
    val accentTheme: AccentTheme = AccentTheme.DYNAMIC,
    val processingMode: ProcessingMode = ProcessingMode.GEMINI_API,
    val cachedModels: List<String> = emptyList(),
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank()

    val normalizedBaseUrl: String
        get() = baseUrl.trim().ifBlank { DEFAULT_BASE_URL }.trimEnd('/')

    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        val PRESET_MODELS = listOf(
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash",
        )
        val PRESET_DIGEST_HOURS = listOf(8, 9, 10, 11)
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("gemini_api_key")
        val MODEL_NAME = stringPreferencesKey("gemini_model_name")
        val BASE_URL = stringPreferencesKey("gemini_base_url")
        val DIGEST_ENABLED = booleanPreferencesKey("digest_enabled")
        val DIGEST_HOUR = intPreferencesKey("digest_hour")
        val DIGEST_MINUTE = intPreferencesKey("digest_minute")
        val AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val PROCESSING_MODE = stringPreferencesKey("processing_mode")
        val CACHED_MODELS = stringPreferencesKey("cached_models")
    }

    val settingsFlow: Flow<AiSettings> = context.settingsDataStore.data.map { prefs ->
        val accent = runCatching {
            AccentTheme.valueOf(prefs[Keys.ACCENT_THEME].orEmpty())
        }.getOrDefault(AccentTheme.DYNAMIC)

        val mode = when (prefs[Keys.PROCESSING_MODE]) {
            ProcessingMode.LOCAL_FAST.name, "LOCAL_ONLY" -> ProcessingMode.LOCAL_FAST
            else -> ProcessingMode.GEMINI_API
        }

        val models = prefs[Keys.CACHED_MODELS]
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        AiSettings(
            apiKey = prefs[Keys.API_KEY].orEmpty(),
            modelName = prefs[Keys.MODEL_NAME].orEmpty().ifBlank { AiSettings.DEFAULT_MODEL },
            baseUrl = prefs[Keys.BASE_URL].orEmpty().ifBlank { AiSettings.DEFAULT_BASE_URL },
            digestEnabled = prefs[Keys.DIGEST_ENABLED] ?: true,
            digestHour = prefs[Keys.DIGEST_HOUR] ?: 9,
            digestMinute = prefs[Keys.DIGEST_MINUTE] ?: 0,
            amoledDark = prefs[Keys.AMOLED_DARK] ?: false,
            accentTheme = accent,
            processingMode = mode,
            cachedModels = models,
        )
    }

    suspend fun getSettings(): AiSettings = settingsFlow.first()

    suspend fun setAmoledDark(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AMOLED_DARK] = enabled
        }
    }

    suspend fun setAccentTheme(accent: AccentTheme) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ACCENT_THEME] = accent.name
        }
    }

    suspend fun setProcessingMode(mode: ProcessingMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PROCESSING_MODE] = mode.name
        }
    }

    suspend fun saveCachedModels(models: List<String>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CACHED_MODELS] = models.distinct().joinToString(",")
        }
    }

    suspend fun saveSettings(
        apiKey: String,
        modelName: String,
        baseUrl: String,
        digestEnabled: Boolean,
        digestHour: Int,
        digestMinute: Int = 0,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = apiKey.trim()
            prefs[Keys.MODEL_NAME] = modelName.trim().ifBlank { AiSettings.DEFAULT_MODEL }
            prefs[Keys.BASE_URL] = baseUrl.trim().ifBlank { AiSettings.DEFAULT_BASE_URL }
            prefs[Keys.DIGEST_ENABLED] = digestEnabled
            prefs[Keys.DIGEST_HOUR] = digestHour.coerceIn(0, 23)
            prefs[Keys.DIGEST_MINUTE] = digestMinute.coerceIn(0, 59)
        }
    }
}
