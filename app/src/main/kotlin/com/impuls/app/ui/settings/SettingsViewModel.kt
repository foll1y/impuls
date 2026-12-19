package com.impuls.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.impuls.app.ai.ConnectionTestResult
import com.impuls.app.ai.GeminiNanoThoughtProcessor
import com.impuls.app.ai.NanoModelStatus
import com.impuls.app.ai.ThoughtProcessor
import com.impuls.app.data.AccentTheme
import com.impuls.app.data.AiSettings
import com.impuls.app.data.CaptureRepository
import com.impuls.app.data.CardRepository
import com.impuls.app.data.ProcessingMode
import com.impuls.app.data.SettingsRepository
import com.impuls.app.export.BackupManager
import com.impuls.app.export.MarkdownExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val apiKey: String = "",
    val modelName: String = AiSettings.DEFAULT_MODEL,
    val baseUrl: String = AiSettings.DEFAULT_BASE_URL,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 9,
    val amoledDark: Boolean = false,
    val accentTheme: AccentTheme = AccentTheme.DYNAMIC,
    val processingMode: ProcessingMode = ProcessingMode.GEMINI_API,
    val availableModels: List<String> = AiSettings.PRESET_MODELS,
    val isLoadingModels: Boolean = false,
    val modelsError: String? = null,
    val nanoStatus: NanoModelStatus? = null,
    val nanoStatusDetail: String? = null,
    val nanoDownloadProgress: String? = null,
    val isCheckingNano: Boolean = false,
    val isTesting: Boolean = false,
    val testResult: ConnectionTestResult? = null,
    val savedNotice: Boolean = false,
    val backupMessage: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val thoughtProcessor: ThoughtProcessor,
    private val geminiNanoProcessor: GeminiNanoThoughtProcessor,
    private val captureRepository: CaptureRepository,
    private val cardRepository: CardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val current = settingsRepository.getSettings()
            _uiState.update {
                it.copy(
                    apiKey = current.apiKey,
                    modelName = current.modelName,
                    baseUrl = current.baseUrl,
                    digestEnabled = current.digestEnabled,
                    digestHour = current.digestHour,
                    amoledDark = current.amoledDark,
                    accentTheme = current.accentTheme,
                    processingMode = current.processingMode,
                    availableModels = current.cachedModels.ifEmpty { AiSettings.PRESET_MODELS },
                )
            }
            refreshNanoStatus()
        }
    }

    fun updateAmoledDark(enabled: Boolean) {
        _uiState.update { it.copy(amoledDark = enabled) }
        viewModelScope.launch {
            settingsRepository.setAmoledDark(enabled)
        }
    }

    fun updateAccentTheme(accent: AccentTheme) {
        _uiState.update { it.copy(accentTheme = accent) }
        viewModelScope.launch {
            settingsRepository.setAccentTheme(accent)
        }
    }

    fun updateProcessingMode(mode: ProcessingMode) {
        _uiState.update { it.copy(processingMode = mode, savedNotice = false) }
        viewModelScope.launch {
            settingsRepository.setProcessingMode(mode)
            if (mode == ProcessingMode.LOCAL_ONLY) {
                refreshNanoStatus()
            }
        }
    }

    fun refreshNanoStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingNano = true) }
            val info = geminiNanoProcessor.checkStatus()
            _uiState.update {
                it.copy(
                    isCheckingNano = false,
                    nanoStatus = info.status,
                    nanoStatusDetail = info.detail,
                )
            }
        }
    }

    fun downloadGeminiNano() {
        viewModelScope.launch {
            geminiNanoProcessor.downloadModel().collect { progressText ->
                _uiState.update { it.copy(nanoDownloadProgress = progressText) }
            }
            refreshNanoStatus()
        }
    }

    fun updateApiKey(value: String) {
        _uiState.update { it.copy(apiKey = value, testResult = null, savedNotice = false, modelsError = null) }
    }

    fun updateModelName(value: String) {
        _uiState.update { it.copy(modelName = value, testResult = null, savedNotice = false) }
    }

    fun updateBaseUrl(value: String) {
        _uiState.update { it.copy(baseUrl = value, testResult = null, savedNotice = false, modelsError = null) }
    }

    fun updateDigestEnabled(enabled: Boolean) {
        _uiState.update { it.copy(digestEnabled = enabled, savedNotice = false) }
    }

    fun updateDigestHour(hour: Int) {
        _uiState.update { it.copy(digestHour = hour, savedNotice = false) }
    }

    fun loadAvailableModels() {
        val current = _uiState.value
        val candidate = AiSettings(
            apiKey = current.apiKey.trim(),
            modelName = current.modelName.trim().ifBlank { AiSettings.DEFAULT_MODEL },
            baseUrl = current.baseUrl.trim().ifBlank { AiSettings.DEFAULT_BASE_URL },
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingModels = true, modelsError = null) }
            val result = thoughtProcessor.listAvailableModels(candidate)
            result.onSuccess { models ->
                val list = models.ifEmpty { AiSettings.PRESET_MODELS }
                settingsRepository.saveCachedModels(list)
                val nextModel = if (list.contains(current.modelName)) current.modelName else list.first()
                _uiState.update {
                    it.copy(
                        isLoadingModels = false,
                        availableModels = list,
                        modelName = nextModel,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingModels = false,
                        modelsError = err.message ?: "Не удалось загрузить модели",
                    )
                }
            }
        }
    }

    fun testConnection() {
        val current = _uiState.value
        val candidate = AiSettings(
            apiKey = current.apiKey.trim(),
            modelName = current.modelName.trim().ifBlank { AiSettings.DEFAULT_MODEL },
            baseUrl = current.baseUrl.trim().ifBlank { AiSettings.DEFAULT_BASE_URL },
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true, testResult = null) }
            val result = thoughtProcessor.testConnection(candidate)
            _uiState.update { it.copy(isTesting = false, testResult = result) }
            if (result is ConnectionTestResult.Success) {
                loadAvailableModels()
            }
        }
    }

    fun save(onSaved: (digestEnabled: Boolean, digestHour: Int) -> Unit) {
        val current = _uiState.value
        viewModelScope.launch {
            settingsRepository.saveSettings(
                apiKey = current.apiKey,
                modelName = current.modelName,
                baseUrl = current.baseUrl,
                digestEnabled = current.digestEnabled,
                digestHour = current.digestHour,
            )
            if (current.processingMode == ProcessingMode.LOCAL_ONLY || current.apiKey.isNotBlank()) {
                captureRepository.retryAllFailed()
            }
            _uiState.update { it.copy(savedNotice = true) }
            onSaved(current.digestEnabled, current.digestHour)
        }
    }

    fun exportAllMarkdown(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val cards = cardRepository.observeCards().first()
            onReady(MarkdownExporter.formatAll(cards))
        }
    }

    fun buildBackupJson(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val cards = cardRepository.observeCards().first()
            onReady(BackupManager.serializeCards(cards))
            _uiState.update { it.copy(backupMessage = "Бэкап сохранён (карточек: ${cards.size})") }
        }
    }

    fun restoreFromBackupJson(
        rawJson: String,
        onRescheduleReminders: (List<Pair<Long, Long>>) -> Unit,
    ) {
        viewModelScope.launch {
            val parsed = BackupManager.deserializeCards(rawJson)
            parsed.onSuccess { cards ->
                val count = cardRepository.importCards(cards)
                val upcoming = cardRepository.getUpcomingReminders()
                onRescheduleReminders(
                    upcoming.mapNotNull { c -> c.remindAtMillis?.let { c.id to it } },
                )
                _uiState.update {
                    it.copy(
                        backupMessage = if (count > 0) {
                            "Восстановлено карточек: $count"
                        } else {
                            "Все карточки из бэкапа уже есть в базе"
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(backupMessage = "Ошибка файла бэкапа: ${err.localizedMessage ?: "неверный JSON"}")
                }
            }
        }
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            thoughtProcessor: ThoughtProcessor,
            geminiNanoProcessor: GeminiNanoThoughtProcessor,
            captureRepository: CaptureRepository,
            cardRepository: CardRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    settingsRepository = settingsRepository,
                    thoughtProcessor = thoughtProcessor,
                    geminiNanoProcessor = geminiNanoProcessor,
                    captureRepository = captureRepository,
                    cardRepository = cardRepository,
                ) as T
            }
        }
    }
}
