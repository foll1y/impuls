package com.impuls.app.ui.capture

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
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
import com.impuls.app.util.ImageCaptureHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZonedDateTime

class CaptureActivity : ComponentActivity() {

    private lateinit var recorder: AudioRecorder
    private val viewModel: CaptureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        recorder = AudioRecorder(this)

        if (savedInstanceState == null) {
            dispatchIncomingIntent(intent)
        }

        val app = application as ImpulsApplication

        setContent {
            val loadedSettings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val themeSettings = loadedSettings ?: AiSettings()
            ImpulsTheme(
                amoledDark = themeSettings.amoledDark,
                accentTheme = themeSettings.accentTheme,
            ) {
                CaptureOverlaySheet(
                    viewModel = viewModel,
                    loadedSettings = loadedSettings,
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
                    onSaveImage = { imagePath, caption ->
                        app.captureRepository.enqueueImage(imagePath, caption)
                        Toast.makeText(this, "Фото отправлено в очередь на разбор", Toast.LENGTH_SHORT).show()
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
                        viewModel.discardUnsavedFiles()
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    private fun dispatchIncomingIntent(intent: Intent?) {
        viewModel.handleIncomingIntent(
            modeExtra = intent?.getStringExtra(EXTRA_MODE),
            sharedText = extractSharedText(intent),
            sharedImageUri = extractSharedImageUri(intent),
        )
    }

    private fun extractSharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("text/") != true) return null
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        return listOf(subject, text).filter { it.isNotEmpty() }.joinToString("\n").takeIf { it.isNotEmpty() }
    }

    private fun extractSharedImageUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("image/") != true) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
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
        const val MODE_PHOTO = "photo"

        fun createIntent(context: Context, mode: String = MODE_VOICE): Intent =
            Intent(context, CaptureActivity::class.java).apply {
                putExtra(EXTRA_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
    }
}

@Composable
private fun CaptureOverlaySheet(
    viewModel: CaptureViewModel,
    loadedSettings: AiSettings?,
    recorder: AudioRecorder,
    hasAudioPermission: () -> Boolean,
    onSaveAudio: suspend (String) -> Unit,
    onSaveTextCloud: suspend (String) -> Unit,
    onSaveImage: suspend (String, String?) -> Unit,
    onParseLocalInstant: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isLocalFastMode = loadedSettings?.processingMode == ProcessingMode.LOCAL_FAST

    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var permissionDenied by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Import shared image URI if launched from Share Sheet or onNewIntent
    LaunchedEffect(state.pendingSharedImageUri) {
        val uri = state.pendingSharedImageUri ?: return@LaunchedEffect
        viewModel.consumeSharedImageUri()
        val saved = withContext(Dispatchers.IO) {
            ImageCaptureHelper.copyAndCompressUri(context, uri)
        }
        if (saved != null) {
            viewModel.setSelectedImagePath(saved.absolutePath)
        } else {
            viewModel.setError("Не удалось прочитать изображение")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    ImageCaptureHelper.copyAndCompressUri(context, uri)
                }
                if (saved != null) {
                    viewModel.setSelectedImagePath(saved.absolutePath)
                } else {
                    viewModel.setError("Не удалось загрузить картинку")
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val path = state.pendingCameraFilePath
        viewModel.setPendingCameraFilePath(null)
        val file = path?.let { File(it) }
        if (success && file != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    ImageCaptureHelper.compressExistingFile(file)
                }
                if (compressed != null) {
                    viewModel.setSelectedImagePath(compressed.absolutePath)
                }
            }
        } else {
            file?.delete()
        }
    }

    fun launchCamera() {
        val file = ImageCaptureHelper.createTempCameraFile(context)
        viewModel.setPendingCameraFilePath(file.absolutePath)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        runCatching {
            cameraLauncher.launch(uri)
        }.onFailure {
            viewModel.setPendingCameraFilePath(null)
            file.delete()
            viewModel.setError("Не удалось открыть камеру")
        }
    }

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
                viewModel.setError("Ничего не распознано — попробуй ещё раз")
            }
        }
    }

    fun launchNativeVoiceInput() {
        viewModel.setError(null)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Диктуй мысли для Impuls...")
        }
        runCatching {
            nativeVoiceLauncher.launch(intent)
        }.onFailure {
            viewModel.setError("Системный голосовой ввод недоступен на устройстве")
        }
    }

    fun startCloudAudioRecording() {
        viewModel.setError(null)
        runCatching {
            recorder.start()
            isRecording = true
            elapsedSeconds = 0
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }.onFailure { err ->
            isRecording = false
            viewModel.setError("Не удалось запустить микрофон: ${err.localizedMessage ?: "ошибка"}")
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenied = false
            if (state.mode == CaptureOverlayMode.VOICE && loadedSettings != null && !isLocalFastMode && !isRecording) {
                startCloudAudioRecording()
            }
        } else {
            permissionDenied = true
        }
    }

    // Wait for DataStore to emit real settings before starting voice capture to avoid first-frame race.
    LaunchedEffect(state.mode, loadedSettings?.processingMode) {
        val settings = loadedSettings ?: return@LaunchedEffect
        val localMode = settings.processingMode == ProcessingMode.LOCAL_FAST
        if (state.mode == CaptureOverlayMode.VOICE) {
            if (localMode) {
                if (isRecording) {
                    recorder.cancel()
                    isRecording = false
                }
                if (!state.launchedLocalVoiceOnce) {
                    viewModel.markLocalVoiceLaunched()
                    launchNativeVoiceInput()
                }
            } else {
                if (hasAudioPermission()) {
                    if (!isRecording) startCloudAudioRecording()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        } else if (isRecording) {
            recorder.cancel()
            isRecording = false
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
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ModeSegmentPill(
                            label = "Голос",
                            icon = Icons.Rounded.Mic,
                            selected = state.mode == CaptureOverlayMode.VOICE,
                            onClick = { viewModel.selectMode(CaptureOverlayMode.VOICE) },
                        )
                        ModeSegmentPill(
                            label = "Текст",
                            icon = Icons.Rounded.EditNote,
                            selected = state.mode == CaptureOverlayMode.TEXT_DUMP,
                            onClick = { viewModel.selectMode(CaptureOverlayMode.TEXT_DUMP) },
                        )
                        ModeSegmentPill(
                            label = "Фото",
                            icon = Icons.Rounded.Image,
                            selected = state.mode == CaptureOverlayMode.PHOTO,
                            onClick = { viewModel.selectMode(CaptureOverlayMode.PHOTO) },
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                when (state.mode) {
                    CaptureOverlayMode.VOICE -> VoiceCaptureSection(
                        isLocalFastMode = isLocalFastMode,
                        isRecording = isRecording,
                        elapsedSeconds = elapsedSeconds,
                        amplitude = amplitude,
                        permissionDenied = permissionDenied,
                        errorMessage = state.errorMessage,
                        onLaunchNativeVoice = ::launchNativeVoiceInput,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onStartRecording = ::startCloudAudioRecording,
                        onFinishRecording = {
                            isRecording = false
                            val savedFile = recorder.stop()
                            if (savedFile != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch { onSaveAudio(savedFile.absolutePath) }
                            } else {
                                viewModel.setError("Запись слишком короткая, попробуй ещё раз")
                            }
                        },
                        onDismiss = onDismiss,
                    )

                    CaptureOverlayMode.TEXT_DUMP -> TextDumpSection(
                        dumpText = state.dumpText,
                        isLocalFastMode = isLocalFastMode,
                        onDumpTextChange = viewModel::updateDumpText,
                        onSubmit = {
                            val text = state.dumpText.trim()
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
                        onDismiss = onDismiss,
                    )

                    CaptureOverlayMode.PHOTO -> PhotoCaptureSection(
                        selectedImagePath = state.selectedImagePath,
                        photoCaption = state.photoCaption,
                        errorMessage = state.errorMessage,
                        onPhotoCaptionChange = viewModel::updatePhotoCaption,
                        onLaunchCamera = ::launchCamera,
                        onLaunchGallery = { galleryLauncher.launch("image/*") },
                        onSubmit = {
                            val path = state.selectedImagePath
                            if (path != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch { onSaveImage(path, state.photoCaption) }
                            }
                        },
                        onDismiss = onDismiss,
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
