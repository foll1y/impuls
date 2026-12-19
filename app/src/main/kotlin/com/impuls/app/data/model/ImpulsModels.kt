package com.impuls.app.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class CardType(val labelRu: String) {
    TASK("Дело"),
    IDEA("Идея"),
    PLAN("План"),
    NOTE("Заметка"),
}

enum class CardStatus(val labelRu: String) {
    INBOX("Входящие"),
    ACTIVE("Активно"),
    DONE("Готово"),
    ARCHIVED("Архив"),
}

enum class CaptureInputType {
    AUDIO,
    TEXT,
    IMAGE,
}

enum class CaptureStatus {
    PENDING,
    PROCESSING,
    DONE,
    FAILED,
}

@Serializable
data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isDone: Boolean = false,
)

data class ImpulsCard(
    val id: Long = 0L,
    val syncId: String = UUID.randomUUID().toString(),
    val captureId: Long? = null,
    val type: CardType = CardType.TASK,
    val title: String,
    val body: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val remindAtMillis: Long? = null,
    val status: CardStatus = CardStatus.ACTIVE,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ThoughtCapture(
    val id: Long = 0L,
    val inputType: CaptureInputType,
    val audioFilePath: String? = null,
    val imageFilePath: String? = null,
    val rawText: String? = null,
    val status: CaptureStatus = CaptureStatus.PENDING,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)
