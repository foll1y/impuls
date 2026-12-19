package com.impuls.app.data

import com.impuls.app.data.local.CaptureDao
import com.impuls.app.data.local.CardDao
import com.impuls.app.data.local.toDomain
import com.impuls.app.data.local.toEntity
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.ImpulsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface CardRepository {
    fun observeCards(): Flow<List<ImpulsCard>>
    fun observeCard(id: Long): Flow<ImpulsCard?>
    fun observeQueueCount(): Flow<Int>
    suspend fun getCard(id: Long): ImpulsCard?
    suspend fun getUpcomingReminders(nowMillis: Long = System.currentTimeMillis()): List<ImpulsCard>
    suspend fun saveCard(card: ImpulsCard): Long
    suspend fun importCards(cards: List<ImpulsCard>): Int
    suspend fun updateStatus(id: Long, status: CardStatus)
    suspend fun toggleChecklistItem(cardId: Long, itemId: String)
    suspend fun deleteCard(id: Long)
}

class RoomCardRepository(
    private val cardDao: CardDao,
    private val captureDao: CaptureDao,
) : CardRepository {

    override fun observeCards(): Flow<List<ImpulsCard>> =
        cardDao.observeAllCards().map { list -> list.map { it.toDomain() } }

    override fun observeCard(id: Long): Flow<ImpulsCard?> =
        cardDao.observeById(id).map { it?.toDomain() }

    override fun observeQueueCount(): Flow<Int> =
        captureDao.observeActiveQueueCount()

    override suspend fun getCard(id: Long): ImpulsCard? =
        cardDao.getById(id)?.toDomain()

    override suspend fun getUpcomingReminders(nowMillis: Long): List<ImpulsCard> =
        cardDao.getUpcomingReminders(nowMillis).map { it.toDomain() }

    override suspend fun saveCard(card: ImpulsCard): Long {
        val now = System.currentTimeMillis()
        val toSave = if (card.id == 0L) {
            card.copy(createdAtMillis = now, updatedAtMillis = now)
        } else {
            card.copy(updatedAtMillis = now)
        }
        return cardDao.upsert(toSave.toEntity())
    }

    override suspend fun importCards(cards: List<ImpulsCard>): Int {
        var imported = 0
        cards.forEach { incoming ->
            val existing = cardDao.getBySyncId(incoming.syncId)
            if (existing == null) {
                cardDao.upsert(incoming.copy(id = 0L, captureId = null).toEntity())
                imported++
            } else if (incoming.updatedAtMillis > existing.updatedAtMillis) {
                cardDao.upsert(incoming.copy(id = existing.id, captureId = existing.captureId).toEntity())
                imported++
            }
        }
        return imported
    }

    override suspend fun updateStatus(id: Long, status: CardStatus) {
        cardDao.updateStatus(
            id = id,
            status = status.name,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    override suspend fun toggleChecklistItem(cardId: Long, itemId: String) {
        val card = cardDao.getById(cardId)?.toDomain() ?: return
        val updatedChecklist = card.checklist.map { item ->
            if (item.id == itemId) item.copy(isDone = !item.isDone) else item
        }
        cardDao.upsert(
            card.copy(
                checklist = updatedChecklist,
                updatedAtMillis = System.currentTimeMillis(),
            ).toEntity(),
        )
    }

    override suspend fun deleteCard(id: Long) {
        cardDao.deleteById(id)
    }
}
