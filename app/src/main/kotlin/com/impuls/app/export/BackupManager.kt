package com.impuls.app.export

import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ImpulsBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val cards: List<BackupCardDto> = emptyList(),
)

@Serializable
data class BackupCardDto(
    val syncId: String,
    val type: String,
    val title: String,
    val body: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val remindAtMillis: Long? = null,
    val status: String = CardStatus.ACTIVE.name,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

object BackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun serializeCards(cards: List<ImpulsCard>): String {
        val payload = ImpulsBackupPayload(
            schemaVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            cards = cards.map { card ->
                BackupCardDto(
                    syncId = card.syncId.ifBlank { UUID.randomUUID().toString() },
                    type = card.type.name,
                    title = card.title,
                    body = card.body,
                    checklist = card.checklist,
                    tags = card.tags,
                    remindAtMillis = card.remindAtMillis,
                    status = card.status.name,
                    createdAtMillis = card.createdAtMillis,
                    updatedAtMillis = card.updatedAtMillis,
                )
            },
        )
        return json.encodeToString(payload)
    }

    fun deserializeCards(rawJson: String): Result<List<ImpulsCard>> = runCatching {
        val payload = json.decodeFromString<ImpulsBackupPayload>(rawJson)
        payload.cards.map { dto ->
            ImpulsCard(
                id = 0L,
                syncId = dto.syncId.ifBlank { UUID.randomUUID().toString() },
                captureId = null,
                type = runCatching { CardType.valueOf(dto.type) }.getOrDefault(CardType.NOTE),
                title = dto.title,
                body = dto.body,
                checklist = dto.checklist,
                tags = dto.tags,
                remindAtMillis = dto.remindAtMillis,
                status = runCatching { CardStatus.valueOf(dto.status) }.getOrDefault(CardStatus.ACTIVE),
                createdAtMillis = dto.createdAtMillis,
                updatedAtMillis = dto.updatedAtMillis,
            )
        }
    }
}
