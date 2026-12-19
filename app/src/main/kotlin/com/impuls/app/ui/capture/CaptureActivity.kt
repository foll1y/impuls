package com.impuls.app.ui.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.impuls.app.ImpulsApplication
import com.impuls.app.audio.AudioRecorder
import com.impuls.app.data.AiSettings
import com.impuls.app.data.ProcessingMode
import com.impuls.app.ui.theme.ImpulsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class CaptureOverlayMode {
    VOICE,
    TEXT_DUMP,
}

class CaptureActivity : ComponentActivity() {

    private lateinit var recorder: AudioRecorder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        recorder = AudioRecorder(this)

        val app = application as ImpulsApplication
        val initialMode = if (intent?.getStringExtra(EXTRA_MODE) == MODE_TEXT) {
            CaptureOverlayMode.TEXT_DUMP
        } else {
            CaptureOverlayMode.VOICE
        }

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AiSettings(),
            )
            ImpulsTheme(
                amoledDark = settings.amoledDark,
                accentTheme = settings.accentTheme,
            ) {
                CaptureOverlaySheet(
                    initialMode = initialMode,
                    isLocalMode = settings.processingMode == ProcessingMode.LOCAL_ONLY,
                    recorder = recorder,
                    hasAudioPermission = {
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                    },
                    onSaveAudio = { filePath ->
                        app.captureRepository.enqueueAudio(filePath)
                        Toast.makeText(this, "Голосовая сохранена в очередь", Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onSaveText = { rawText ->
                        app.captureRepository.enqueueText(rawText)
                        val msg = if (settings.processingMode == ProcessingMode.LOCAL_ONLY) {
                            "Разбираю локально..."
                        } else {
                            "Текст сохранён в очередь"
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onDismiss = {
                        recorder.cancel()
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        if (::recorder.isInitialized && recorder.isRecording) {
            recorder.cancel()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "capture_mode"
        const val MODE_VOICE = "voice"
        const val MODE_TEXT = "text"

        fun createIntent(context: Context, mode: String = MODE_VOICE): Intent =
            Intent(context, CaptureActivity::class.java).apply {
                putExtra(EXTRA_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
    }
}

@Composable
private fun CaptureOverlaySheet(
    initialMode: CaptureOverlayMode,
    isLocalMode: Boolean,
    recorder: AudioRecorder,
    hasAudioPermission: () -> Boolean,
    onSaveAudio: suspend (String) -> Unit,
    onSaveText: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initialMode) }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var liveTranscript by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    var dumpText by remember { mutableStateOf("") }

    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    fun stopLocalSpeech() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun launchRecognizer(useOnDevice: Boolean, preferOffline: Boolean) {
        stopLocalSpeech()
        liveTranscript = ""
        val sr = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    amplitude = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    isRecording = false
                }
                override fun onError(error: Int) {
                    if (useOnDevice && (error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) &&
                        liveTranscript.isBlank() &&
                        SpeechRecognizer.isRecognitionAvailable(context)
                    ) {
                        // Fallback to standard recognizer if on-device ru-RU failed
                        launchRecognizer(useOnDevice = false, preferOffline = false)
                        return
                    }
                    isRecording = false
                    if (liveTranscript.isBlank()) {
                        errorMessage = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "Речь не расслышана — попробуй говорить чуть громче"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Ничего не услышал — нажми «Начать»"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Для распознавания нужен скачанный русский оффлайн-пакет или сеть"
                            else -> "Ошибка распознавания (код $error), попробуй ещё раз"
                        }
                    }
                }
                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) liveTranscript = text
                    isRecording = false
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) liveTranscript = partial
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            },
        )
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        speechRecognizer = sr
        isRecording = true
        elapsedSeconds = 0
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sr.startListening(intent)
    }

    fun startRecording() {
        errorMessage = null
        val canOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val canStandard = SpeechRecognizer.isRecognitionAvailable(context)

        if (isLocalMode && (canOnDevice || canStandard)) {
            if (canOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val probe = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                val probeIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                }
                probe.checkRecognitionSupport(
                    probeIntent,
                    ContextCompat.getMainExecutor(context),
                    object : RecognitionSupportCallback {
                        override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                            val installedRu = recognitionSupport.installedOnDeviceLanguages.any {
                                it.startsWith("ru", ignoreCase = true)
                            }
                            if (installedRu) {
                                probe.destroy()
                                launchRecognizer(useOnDevice = true, preferOffline = true)
                            } else {
                                val downloadableRu = recognitionSupport.supportedOnDeviceLanguages.any {
                                    it.startsWith("ru", ignoreCase = true)
                                }
                                if (downloadableRu) {
                                    runCatching { probe.triggerModelDownload(probeIntent) }
                                }
                                probe.destroy()
                                launchRecognizer(
                                    useOnDevice = !canStandard,
                                    preferOffline = false,
                                )
                            }
                        }

                        override fun onError(error: Int) {
                            probe.destroy()
                            launchRecognizer(
                                useOnDevice = !canStandard,
                                preferOffline = false,
                            )
                        }
                    },
                )
            } else {
                launchRecognizer(useOnDevice = canOnDevice, preferOffline = canOnDevice)
            }
        } else {
            runCatching {
                recorder.start()
                isRecording = true
                elapsedSeconds = 0
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }.onFailure { err ->
                isRecording = false
                errorMessage = "Не удалось запустить микрофон: ${err.localizedMessage ?: "ошибка"}"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenied = false
            if (mode == CaptureOverlayMode.VOICE && !isRecording) {
                startRecording()
            }
        } else {
            permissionDenied = true
        }
    }

    LaunchedEffect(mode, isLocalMode) {
        if (mode == CaptureOverlayMode.VOICE) {
            if (hasAudioPermission()) {
                if (!isRecording) startRecording()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            if (isRecording) {
                stopLocalSpeech()
                recorder.cancel()
                isRecording = false
            }
        }
    }

    LaunchedEffect(isRecording, isLocalMode) {
        var ticks = 0
        while (isRecording) {
            if (!isLocalMode) {
                amplitude = recorder.getNormalizedAmplitude()
            }
            delay(100)
            ticks++
            if (ticks % 10 == 0) {
                elapsedSeconds = ticks / 10
            }
        }
        amplitude = 0f
    }

    DisposableEffect(Unit) {
        onDispose {
            stopLocalSpeech()
            if (recorder.isRecording) {
                recorder.cancel()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {
                    stopLocalSpeech()
                    onDismiss()
                },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)),
                )

                Spacer(Modifier.height(16.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = CircleShape,
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModeSegmentPill(
                            label = if (isLocalMode) "Голос · Оффлайн" else "Голос",
                            icon = Icons.Rounded.Mic,
                            selected = mode == CaptureOverlayMode.VOICE,
                            onClick = { mode = CaptureOverlayMode.VOICE },
                        )
                        ModeSegmentPill(
                            label = "Текст-поток",
                            icon = Icons.Rounded.EditNote,
                            selected = mode == CaptureOverlayMode.TEXT_DUMP,
                            onClick = { mode = CaptureOverlayMode.TEXT_DUMP },
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                if (mode == CaptureOverlayMode.VOICE) {
                    val pulseScale by animateFloatAsState(
                        targetValue = if (isRecording) 1f + (amplitude * 0.38f) else 1f,
                        label = "micPulse",
                    )

                    Box(
                        modifier = Modifier.size(110.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isRecording) {
                            Box(
                                modifier = Modifier
                                    .size(90.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isRecording) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Rounded.Mic else Icons.Rounded.Stop,
                                contentDescription = null,
                                tint = if (isRecording) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val barMultipliers = listOf(0.45f, 0.75f, 1.0f, 0.65f, 0.95f, 0.7f, 0.4f)
                    Row(
                        modifier = Modifier.height(26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        barMultipliers.forEach { mult ->
                            val targetHeight = if (isRecording) {
                                (8f + (amplitude * 18f * mult) + (mult * 4f)).coerceIn(6f, 26f)
                            } else {
                                6f
                            }
                            val barHeight by animateDpAsState(
                                targetValue = targetHeight.dp,
                                label = "waveBar",
                            )
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(barHeight)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = when {
                            permissionDenied -> "Нужен доступ к микрофону"
                            errorMessage != null -> errorMessage!!
                            isRecording -> "Слушаю · ${formatDuration(elapsedSeconds)}"
                            isLocalMode && liveTranscript.isNotBlank() -> "Готово к разбору"
                            else -> "Нажми «Начать»"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    Spacer(Modifier.height(6.dp))

                    if (isLocalMode && liveTranscript.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        ) {
                            Text(
                                text = liveTranscript,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        Text(
                            text = if (isLocalMode) {
                                "Оффлайн-речь → разбор на устройстве (Gemini Nano)"
                            } else {
                                "Говори как есть — Impuls сам разберёт на карточки"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                stopLocalSpeech()
                                onDismiss()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Отмена")
                        }

                        if (permissionDenied) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text("Разрешить")
                            }
                        } else if (isLocalMode) {
                            if (liveTranscript.isNotBlank()) {
                                Button(
                                    onClick = {
                                        stopLocalSpeech()
                                        isRecording = false
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val finalText = liveTranscript.trim()
                                        scope.launch { onSaveText(finalText) }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Готово")
                                }
                            } else if (isRecording) {
                                Button(
                                    onClick = {
                                        speechRecognizer?.stopListening()
                                        isRecording = false
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                ) {
                                    Text("Стоп")
                                }
                            } else {
                                Button(
                                    onClick = { startRecording() },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Начать")
                                }
                            }
                        } else if (isRecording) {
                            Button(
                                onClick = {
                                    isRecording = false
                                    val savedFile = recorder.stop()
                                    if (savedFile != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        scope.launch { onSaveAudio(savedFile.absolutePath) }
                                    } else {
                                        errorMessage = "Запись слишком короткая, попробуй ещё раз"
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Готово")
                            }
                        } else {
                            Button(
                                onClick = { startRecording() },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Начать")
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        BasicTextField(
                            value = dumpText,
                            onValueChange = { dumpText = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            minLines = 4,
                            maxLines = 8,
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                ) {
                                    if (dumpText.isEmpty()) {
                                        Text(
                                            text = "Выгрузи поток мыслей как есть — Impuls сам нарежет на дела, идеи и планы...",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Text("Отмена")
                        }
                        Button(
                            onClick = {
                                val text = dumpText.trim()
                                if (text.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch { onSaveText(text) }
                                }
                            },
                            enabled = dumpText.isNotBlank(),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isLocalMode) "Разобрать" else "В очередь")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ModeSegmentPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
