package com.impuls.app.ui.capture

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.impuls.app.ImpulsApplication
import com.impuls.app.ai.LocalThoughtProcessor
import com.impuls.app.audio.AudioRecorder
import com.impuls.app.data.AiSettings
import com.impuls.app.data.ProcessingMode
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import com.impuls.app.notifications.ReminderScheduler
import com.impuls.app.ui.theme.ImpulsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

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
                    isLocalFastMode = settings.processingMode == ProcessingMode.LOCAL_FAST,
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
                    onSaveTextCloud = { rawText ->
                        app.captureRepository.enqueueText(rawText)
                        Toast.makeText(this, "Текст сохранён в очередь", Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onParseLocalInstant = { rawText ->
                        val parsed = LocalThoughtProcessor.parse(rawText, ZonedDateTime.now())
                        parsed.cards.forEach { item ->
                            val savedId = app.cardRepository.saveCard(
                                ImpulsCard(
                                    type = item.type,
                                    title = item.title,
                                    body = item.body,
                                    checklist = item.checklist.map { ChecklistItem(text = it) },
                                    tags = item.tags,
                                    remindAtMillis = item.remindAtMillis,
                                    status = CardStatus.INBOX,
                                ),
                            )
                            item.remindAtMillis?.let { remindAt ->
                                ReminderScheduler.scheduleCardReminder(this, savedId, remindAt)
                            }
                        }
                        val count = parsed.cards.size
                        Toast.makeText(
                            this,
                            if (count == 1) "Карточка создана локально" else "Создано карточек: $count",
                            Toast.LENGTH_SHORT,
                        ).show()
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
    isLocalFastMode: Boolean,
    recorder: AudioRecorder,
    hasAudioPermission: () -> Boolean,
    onSaveAudio: suspend (String) -> Unit,
    onSaveTextCloud: suspend (String) -> Unit,
    onParseLocalInstant: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(initialMode) }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    var dumpText by remember { mutableStateOf("") }
    var launchedLocalVoiceOnce by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val nativeVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { onParseLocalInstant(spoken) }
            } else {
                errorMessage = "Ничего не распознано — попробуй ещё раз"
            }
        }
    }

    fun launchNativeVoiceInput() {
        errorMessage = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Диктуй мысли для Impuls...")
        }
        runCatching {
            nativeVoiceLauncher.launch(intent)
        }.onFailure {
            errorMessage = "Системный голосовой ввод недоступен на устройстве"
        }
    }

    fun startCloudAudioRecording() {
        errorMessage = null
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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenied = false
            if (mode == CaptureOverlayMode.VOICE && !isLocalFastMode && !isRecording) {
                startCloudAudioRecording()
            }
        } else {
            permissionDenied = true
        }
    }

    LaunchedEffect(mode, isLocalFastMode) {
        if (mode == CaptureOverlayMode.VOICE) {
            if (isLocalFastMode) {
                if (isRecording) {
                    recorder.cancel()
                    isRecording = false
                }
                if (!launchedLocalVoiceOnce) {
                    launchedLocalVoiceOnce = true
                    launchNativeVoiceInput()
                }
            } else {
                if (hasAudioPermission()) {
                    if (!isRecording) startCloudAudioRecording()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        } else {
            if (isRecording) {
                recorder.cancel()
                isRecording = false
            }
        }
    }

    LaunchedEffect(isRecording) {
        var ticks = 0
        while (isRecording) {
            amplitude = recorder.getNormalizedAmplitude()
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
                onClick = onDismiss,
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
                            label = if (isLocalFastMode) "Голос · Локально" else "Голос",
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

                Spacer(Modifier.height(22.dp))

                if (mode == CaptureOverlayMode.VOICE) {
                    val pulseScale by animateFloatAsState(
                        targetValue = if (isRecording) 1f + (amplitude * 0.38f) else 1f,
                        label = "micPulse",
                    )

                    Box(
                        modifier = Modifier.size(116.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isRecording) {
                            Box(
                                modifier = Modifier
                                    .size(94.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isRecording || isLocalFastMode) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                )
                                .clickable(enabled = isLocalFastMode) { launchNativeVoiceInput() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isRecording || isLocalFastMode) Icons.Rounded.Mic else Icons.Rounded.Stop,
                                contentDescription = null,
                                tint = if (isRecording || isLocalFastMode) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }

                    if (!isLocalFastMode) {
                        Spacer(Modifier.height(12.dp))
                        val barMultipliers = listOf(0.45f, 0.75f, 1.0f, 0.65f, 0.95f, 0.7f, 0.4f)
                        Row(
                            modifier = Modifier.height(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            barMultipliers.forEach { mult ->
                                val targetHeight = if (isRecording) {
                                    (8f + (amplitude * 20f * mult) + (mult * 4f)).coerceIn(6f, 28f)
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
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = when {
                            permissionDenied -> "Нужен доступ к микрофону"
                            errorMessage != null -> errorMessage!!
                            isLocalFastMode -> "Быстрый локальный ввод"
                            isRecording -> "Слушаю · ${formatDuration(elapsedSeconds)}"
                            else -> "Нажми «Начать»"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = if (isLocalFastMode) {
                            "Системный голосовой ввод → мгновенная нарезка на карточки"
                        } else {
                            "Говори как есть — без сети запись подождёт в очереди"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(24.dp))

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
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Отмена")
                        }

                        if (isLocalFastMode) {
                            Button(
                                onClick = { launchNativeVoiceInput() },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Диктовать")
                            }
                        } else if (permissionDenied) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text("Разрешить")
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
                                onClick = { startCloudAudioRecording() },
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
                                    scope.launch {
                                        if (isLocalFastMode) {
                                            onParseLocalInstant(text)
                                        } else {
                                            onSaveTextCloud(text)
                                        }
                                    }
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
                            Text(if (isLocalFastMode) "Разобрать" else "В очередь")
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
