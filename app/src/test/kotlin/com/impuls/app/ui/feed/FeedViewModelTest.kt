package com.impuls.app.ui.feed

import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedViewModelTest {

    private val sampleCards = listOf(
        ImpulsCard(
            id = 1,
            type = CardType.TASK,
            title = "Купить корм коту",
            checklist = listOf(ChecklistItem(id = "c1", text = "Корм")),
            tags = listOf("покупки", "дом"),
            status = CardStatus.INBOX,
        ),
        ImpulsCard(
            id = 2,
            type = CardType.IDEA,
            title = "Телеграм-бот с мемами",
            body = "Скидывает мемы по расписанию",
            tags = listOf("проекты"),
            status = CardStatus.ACTIVE,
        ),
        ImpulsCard(
            id = 3,
            type = CardType.PLAN,
            title = "Стоматолог во вторник",
            status = CardStatus.DONE,
        ),
        ImpulsCard(
            id = 4,
            type = CardType.NOTE,
            title = "Старая заметка",
            status = CardStatus.ARCHIVED,
        ),
    )

    @Test
    fun allFilter_returnsInboxAndActiveOnly() {
        val result = FeedViewModel.filterCards(sampleCards, FeedFilter.ALL, "")
        assertEquals(listOf(1L, 2L), result.map { it.id })
    }

    @Test
    fun inboxFilter_returnsInboxOnly() {
        val result = FeedViewModel.filterCards(sampleCards, FeedFilter.INBOX, "")
        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun searchMatchesTitleBodyTagsAndChecklist() {
        assertEquals(listOf(1L), FeedViewModel.filterCards(sampleCards, FeedFilter.ALL, "покупки").map { it.id })
        assertEquals(listOf(2L), FeedViewModel.filterCards(sampleCards, FeedFilter.ALL, "расписанию").map { it.id })
        assertEquals(listOf(1L), FeedViewModel.filterCards(sampleCards, FeedFilter.ALL, "корм").map { it.id })
    }

    @Test
    fun doneAndArchivedFilters_workCorrectly() {
        assertEquals(listOf(3L), FeedViewModel.filterCards(sampleCards, FeedFilter.DONE, "").map { it.id })
        assertEquals(listOf(4L), FeedViewModel.filterCards(sampleCards, FeedFilter.ARCHIVED, "").map { it.id })
    }
}
