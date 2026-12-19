package com.impuls.app.ui.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.impuls.app.audio.AudioPlayer
import com.impuls.app.data.model.CaptureInputType
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.ThoughtCapture
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val captureTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM, HH:mm").withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    viewModel: QueueViewModel,
    onBack: () -> Unit,
    onStartVoiceCapture: () -> Unit,
    onOpenCard: (Long) -> Unit,
) {
    val captures by viewModel.captures.collectAsStateWithLifecycle()
    val audioPlayer = remember { AudioPlayer() }
    val playingPath by audioPlayer.playingPath.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Очередь разбора",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = onStartVoiceCapture) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Записать голосом")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (captures.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Очередь пуста",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Все голосовые и текстовые потоки сохраняются сюда и ждут разбора ИИ.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(captures, key = { it.id }) { capture ->
                    CaptureQueueCard(
                        capture = capture,
                        isPlaying = capture.audioFilePath != null && playingPath == capture.audioFilePath,
                        onTogglePlay = {
                            capture.audioFilePath?.let { audioPlayer.toggle(it) }
                        },
                        onRetry = { viewModel.retry(capture.id) },
                        onConvertManual = {
                            viewModel.convertToManualCard(capture, onCreated = onOpenCard)
                        },
                        onDelete = {
                            if (capture.audioFilePath != null && playingPath == capture.audioFilePath) {
                                audioPlayer.stop()
                            }
                            viewModel.delete(capture.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CaptureQueueCard(
    capture: ThoughtCapture,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    onConvertManual: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusLabel = when (capture.status) {
        CaptureStatus.PENDING -> "Ждёт разбора"
        CaptureStatus.PROCESSING -> "Разбирается..."
        CaptureStatus.DONE -> "Разобрано"
        CaptureStatus.FAILED -> "Ошибка"
    }
    val statusContainer = when (capture.status) {
        CaptureStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer
        CaptureStatus.PROCESSING -> MaterialTheme.colorScheme.primaryContainer
        CaptureStatus.DONE -> MaterialTheme.colorScheme.surfaceVariant
        CaptureStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
    }
    val statusContent = when (capture.status) {
        CaptureStatus.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
        CaptureStatus.PROCESSING -> MaterialTheme.colorScheme.onPrimaryContainer
        CaptureStatus.DONE -> MaterialTheme.colorScheme.onSurfaceVariant
        CaptureStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = when (capture.inputType) {
                        CaptureInputType.AUDIO -> Icons.Rounded.Mic
                        CaptureInputType.IMAGE -> Icons.Rounded.Image
                        CaptureInputType.TEXT -> Icons.Rounded.EditNote
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = captureTimeFormatter.format(Instant.ofEpochMilli(capture.createdAtMillis)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = statusContainer,
                    shape = CircleShape,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (capture.inputType == CaptureInputType.AUDIO && capture.audioFilePath != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalIconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Стоп" else "Слушать",
                        )
                    }
                    Text(
                        text = if (isPlaying) "Воспроизводится..." else "Голосовая запись (.m4a)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (capture.inputType == CaptureInputType.IMAGE) {
                Text(
                    text = "Изображение / скриншот (.jpg)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!capture.rawText.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = capture.rawText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!capture.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = capture.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (capture.status == CaptureStatus.FAILED || capture.status == CaptureStatus.PENDING) {
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Повторить")
                    }
                }
                if (capture.status != CaptureStatus.DONE) {
                    TextButton(onClick = onConvertManual) {
                        Text("В карточку")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Удалить",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
