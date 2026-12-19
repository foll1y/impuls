package com.impuls.app.export

import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    @Test
    fun serializeAndDeserialize_preservesAllCardFields() {
        val original = listOf(
            ImpulsCard(
                id = 10L,
                syncId = "sync-abc-123",
                type = CardType.TASK,
                title = "Купить корм",
                body = "Для кота",
                checklist = listOf(
                    ChecklistItem(id = "i1", text = "Сухой корм", isDone = true),
                    ChecklistItem(id = "i2", text = "Влажный корм", isDone = false),
                ),
                tags = listOf("дом", "покупки"),
                remindAtMillis = 1_800_000_000_000L,
                status = CardStatus.INBOX,
                createdAtMillis = 1_700_000_000_000L,
                updatedAtMillis = 1_700_000_100_000L,
            ),
        )

        val json = BackupManager.serializeCards(original)
        val restoredResult = BackupManager.deserializeCards(json)

        assertTrue(restoredResult.isSuccess)
        val restored = restoredResult.getOrThrow()
        assertEquals(1, restored.size)
        val card = restored.first()
        assertEquals("sync-abc-123", card.syncId)
        assertEquals(CardType.TASK, card.type)
        assertEquals("Купить корм", card.title)
        assertEquals(2, card.checklist.size)
        assertTrue(card.checklist[0].isDone)
        assertEquals(listOf("дом", "покупки"), card.tags)
        assertEquals(1_800_000_000_000L, card.remindAtMillis)
        assertEquals(CardStatus.INBOX, card.status)
    }
}
