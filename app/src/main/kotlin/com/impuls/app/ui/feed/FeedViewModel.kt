package com.impuls.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.impuls.app.data.CardRepository
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ImpulsCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FeedFilter(val labelRu: String) {
    ALL("Все"),
    INBOX("Входящие"),
    TASKS("Дела"),
    IDEAS("Идеи"),
    PLANS("Планы"),
    NOTES("Заметки"),
    DONE("Готово"),
    ARCHIVED("Архив"),
}

data class FeedUiState(
    val cards: List<ImpulsCard> = emptyList(),
    val selectedFilter: FeedFilter = FeedFilter.ALL,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val inboxCount: Int = 0,
    val activeCount: Int = 0,
    val queueCount: Int = 0,
    val filterCounts: Map<FeedFilter, Int> = emptyMap(),
)

class FeedViewModel(
    private val repository: CardRepository,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(FeedFilter.ALL)
    private val searchQuery = MutableStateFlow("")
    private val isSearchActive = MutableStateFlow(false)

    val uiState: StateFlow<FeedUiState> = combine(
        repository.observeCards(),
        repository.observeQueueCount(),
        selectedFilter,
        searchQuery,
        isSearchActive,
    ) { allCards, queueCount, filter, query, searchOpen ->
        val filtered = filterCards(allCards, filter, query)
        val inboxCount = allCards.count { it.status == CardStatus.INBOX }
        val activeCount = allCards.count { it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE }
        val filterCounts = FeedFilter.entries.associateWith { f ->
            filterCards(allCards, f, "").size
        }
        FeedUiState(
            cards = filtered,
            selectedFilter = filter,
            searchQuery = query,
            isSearchActive = searchOpen,
            inboxCount = inboxCount,
            activeCount = activeCount,
            queueCount = queueCount,
            filterCounts = filterCounts,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FeedUiState(),
    )

    fun selectFilter(filter: FeedFilter) {
        selectedFilter.value = filter
    }

    fun setSearchActive(active: Boolean) {
        isSearchActive.value = active
        if (!active) searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setCardStatus(cardId: Long, status: CardStatus) {
        viewModelScope.launch {
            repository.updateStatus(cardId, status)
        }
    }

    fun toggleChecklistItem(cardId: Long, itemId: String) {
        viewModelScope.launch {
            repository.toggleChecklistItem(cardId, itemId)
        }
    }

    companion object {
        fun filterCards(
            cards: List<ImpulsCard>,
            filter: FeedFilter,
            rawQuery: String,
        ): List<ImpulsCard> {
            val byFilter = when (filter) {
                FeedFilter.ALL -> cards.filter { it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE }
                FeedFilter.INBOX -> cards.filter { it.status == CardStatus.INBOX }
                FeedFilter.TASKS -> cards.filter {
                    it.type == CardType.TASK && (it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE)
                }
                FeedFilter.IDEAS -> cards.filter {
                    it.type == CardType.IDEA && (it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE)
                }
                FeedFilter.PLANS -> cards.filter {
                    it.type == CardType.PLAN && (it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE)
                }
                FeedFilter.NOTES -> cards.filter {
                    it.type == CardType.NOTE && (it.status == CardStatus.INBOX || it.status == CardStatus.ACTIVE)
                }
                FeedFilter.DONE -> cards.filter { it.status == CardStatus.DONE }
                FeedFilter.ARCHIVED -> cards.filter { it.status == CardStatus.ARCHIVED }
            }

            val query = rawQuery.trim().lowercase()
            if (query.isEmpty()) return byFilter

            return byFilter.filter { card ->
                card.title.lowercase().contains(query) ||
                    card.body.lowercase().contains(query) ||
                    card.tags.any { it.lowercase().contains(query) } ||
                    card.checklist.any { it.text.lowercase().contains(query) }
            }
        }

        fun factory(repository: CardRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return FeedViewModel(repository) as T
                }
            }
    }
}
