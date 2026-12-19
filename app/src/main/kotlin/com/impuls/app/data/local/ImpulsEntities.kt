package com.impuls.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.impuls.app.data.model.CaptureInputType
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import com.impuls.app.data.model.ThoughtCapture
import kotlinx.serialization.json.Json
import java.util.UUID

private val entityJson = Json { ignoreUnknownKeys = true }

@Entity(tableName = "captures")
data class CaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val inputType: String,
    val audioFilePath: String? = null,
    val imageFilePath: String? = null,
    val rawText: String? = null,
    val status: String,
    val errorMessage: String? = null,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = CaptureEntity::class,
            parentColumns = ["id"],
            childColumns = ["captureId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("captureId"),
        Index("status"),
        Index("type"),
        Index("syncId"),
    ],
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val syncId: String = UUID.randomUUID().toString(),
    val captureId: Long? = null,
    val type: String,
    val title: String,
    val body: String,
    val checklistJson: String,
    val tagsJson: String,
    val remindAtMillis: Long? = null,
    val status: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

fun CardEntity.toDomain(): ImpulsCard {
    val parsedChecklist = runCatching {
        entityJson.decodeFromString<List<ChecklistItem>>(checklistJson)
    }.getOrDefault(emptyList())
    val parsedTags = runCatching {
        entityJson.decodeFromString<List<String>>(tagsJson)
    }.getOrDefault(emptyList())

    return ImpulsCard(
        id = id,
        syncId = syncId.ifBlank { UUID.randomUUID().toString() },
        captureId = captureId,
        type = runCatching { CardType.valueOf(type) }.getOrDefault(CardType.NOTE),
        title = title,
        body = body,
        checklist = parsedChecklist,
        tags = parsedTags,
        remindAtMillis = remindAtMillis,
        status = runCatching { CardStatus.valueOf(status) }.getOrDefault(CardStatus.ACTIVE),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

fun ImpulsCard.toEntity(): CardEntity = CardEntity(
    id = id,
    syncId = syncId.ifBlank { UUID.randomUUID().toString() },
    captureId = captureId,
    type = type.name,
    title = title,
    body = body,
    checklistJson = entityJson.encodeToString(checklist),
    tagsJson = entityJson.encodeToString(tags),
    remindAtMillis = remindAtMillis,
    status = status.name,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
)

fun CaptureEntity.toDomain(): ThoughtCapture = ThoughtCapture(
    id = id,
    inputType = runCatching { CaptureInputType.valueOf(inputType) }.getOrDefault(CaptureInputType.TEXT),
    audioFilePath = audioFilePath,
    imageFilePath = imageFilePath,
    rawText = rawText,
    status = runCatching { CaptureStatus.valueOf(status) }.getOrDefault(CaptureStatus.PENDING),
    errorMessage = errorMessage,
    createdAtMillis = createdAtMillis,
)

fun ThoughtCapture.toEntity(): CaptureEntity = CaptureEntity(
    id = id,
    inputType = inputType.name,
    audioFilePath = audioFilePath,
    imageFilePath = imageFilePath,
    rawText = rawText,
    status = status.name,
    errorMessage = errorMessage,
    createdAtMillis = createdAtMillis,
)
