package com.impuls.app.ui.editor

import com.impuls.app.data.CardRepository
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ImpulsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CardEditorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeCardRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeCardRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun save_newCardCommitsPendingChecklistAndTagAndUsesFallbackTitle() = runTest(testDispatcher) {
        val vm = CardEditorViewModel(fakeRepository, initialCardId = null)
        vm.selectType(CardType.IDEA)
        vm.updateBody("Первая строка идеи\nПодробное описание")
        vm.updateNewChecklistItemText("Проверить прототип")
        vm.updateNewTagText("#Идеи")

        var savedId = 0L
        vm.save { id, _ -> savedId = id }
        advanceUntilIdle()

        assertTrue(savedId > 0L)
        val stored = fakeRepository.getCard(savedId)!!
        assertEquals("Первая строка идеи", stored.title)
        assertEquals(CardType.IDEA, stored.type)
        assertEquals(listOf("Проверить прототип"), stored.checklist.map { it.text })
        assertEquals(listOf("идеи"), stored.tags)
    }

    @Test
    fun save_existingCardPreservesSyncIdAndUpdatesContent() = runTest(testDispatcher) {
        val existingId = fakeRepository.saveCard(
            ImpulsCard(
                syncId = "sync-existing-42",
                type = CardType.TASK,
                title = "Старый заголовок",
                status = CardStatus.ACTIVE,
            ),
        )

        val vm = CardEditorViewModel(fakeRepository, initialCardId = existingId)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isExisting)
        assertEquals("sync-existing-42", vm.uiState.value.syncId)

        vm.updateTitle("Новый заголовок")
        vm.save { _, _ -> }
        advanceUntilIdle()

        val updated = fakeRepository.getCard(existingId)!!
        assertEquals("sync-existing-42", updated.syncId)
        assertEquals("Новый заголовок", updated.title)
    }

    @Test
    fun delete_existingCardRemovesItFromRepository() = runTest(testDispatcher) {
        val existingId = fakeRepository.saveCard(
            ImpulsCard(
                type = CardType.NOTE,
                title = "Удалить меня",
            ),
        )
        val vm = CardEditorViewModel(fakeRepository, initialCardId = existingId)
        advanceUntilIdle()

        var deletedId = -1L
        vm.delete { deletedId = it }
        advanceUntilIdle()

        assertEquals(existingId, deletedId)
        assertEquals(null, fakeRepository.getCard(existingId))
        assertFalse(vm.uiState.value.cardId == 0L)
    }

    private class FakeCardRepository : CardRepository {
        private val items = MutableStateFlow<List<ImpulsCard>>(emptyList())
        private var nextId = 1L

        override fun observeCards(): Flow<List<ImpulsCard>> = items
        override fun observeCard(id: Long): Flow<ImpulsCard?> = items.map { list -> list.find { it.id == id } }
        override fun observeQueueCount(): Flow<Int> = MutableStateFlow(0)
        override suspend fun getCard(id: Long): ImpulsCard? = items.value.find { it.id == id }
        override suspend fun getUpcomingReminders(nowMillis: Long): List<ImpulsCard> =
            items.value.filter { (it.remindAtMillis ?: 0L) > nowMillis }

        override suspend fun saveCard(card: ImpulsCard): Long {
            val id = if (card.id == 0L) nextId++ else card.id
            val stored = card.copy(id = id)
            items.value = items.value.filterNot { it.id == id } + stored
            return id
        }

        override suspend fun importCards(cards: List<ImpulsCard>): Int = cards.size

        override suspend fun updateStatus(id: Long, status: CardStatus) {
            items.value = items.value.map { if (it.id == id) it.copy(status = status) else it }
        }

        override suspend fun deleteCard(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }
}
