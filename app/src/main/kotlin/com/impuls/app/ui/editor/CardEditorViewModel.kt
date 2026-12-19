package com.impuls.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.impuls.app.data.CardRepository
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class CardEditorUiState(
    val cardId: Long = 0L,
    val syncId: String = UUID.randomUUID().toString(),
    val isExisting: Boolean = false,
    val isLoading: Boolean = false,
    val type: CardType = CardType.TASK,
    val status: CardStatus = CardStatus.ACTIVE,
    val title: String = "",
    val body: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val newChecklistItemText: String = "",
    val tags: List<String> = emptyList(),
    val newTagText: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val captureId: Long? = null,
    val remindAtMillis: Long? = null,
) {
    val canSave: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || checklist.isNotEmpty()
}

class CardEditorViewModel(
    private val repository: CardRepository,
    initialCardId: Long?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CardEditorUiState(
            cardId = initialCardId ?: 0L,
            isExisting = initialCardId != null && initialCardId > 0L,
            isLoading = initialCardId != null && initialCardId > 0L,
        ),
    )
    val uiState: StateFlow<CardEditorUiState> = _uiState.asStateFlow()

    init {
        if (initialCardId != null && initialCardId > 0L) {
            viewModelScope.launch {
                val card = repository.getCard(initialCardId)
                if (card != null) {
                    _uiState.update {
                        it.copy(
                            cardId = card.id,
                            syncId = card.syncId,
                            isExisting = true,
                            isLoading = false,
                            type = card.type,
                            status = card.status,
                            title = card.title,
                            body = card.body,
                            checklist = card.checklist,
                            tags = card.tags,
                            createdAtMillis = card.createdAtMillis,
                            captureId = card.captureId,
                            remindAtMillis = card.remindAtMillis,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false, isExisting = false) }
                }
            }
        }
    }

    fun selectType(type: CardType) {
        _uiState.update { it.copy(type = type) }
    }

    fun selectStatus(status: CardStatus) {
        _uiState.update { it.copy(status = status) }
    }

    fun updateTitle(value: String) {
        _uiState.update { it.copy(title = value) }
    }

    fun updateBody(value: String) {
        _uiState.update { it.copy(body = value) }
    }

    fun updateNewChecklistItemText(value: String) {
        _uiState.update { it.copy(newChecklistItemText = value) }
    }

    fun addChecklistItem() {
        val text = _uiState.value.newChecklistItemText.trim()
        if (text.isEmpty()) return
        _uiState.update {
            it.copy(
                checklist = it.checklist + ChecklistItem(text = text),
                newChecklistItemText = "",
            )
        }
    }

    fun toggleChecklistItem(itemId: String) {
        _uiState.update { state ->
            state.copy(
                checklist = state.checklist.map { item ->
                    if (item.id == itemId) item.copy(isDone = !item.isDone) else item
                },
            )
        }
    }

    fun removeChecklistItem(itemId: String) {
        _uiState.update { state ->
            state.copy(checklist = state.checklist.filterNot { it.id == itemId })
        }
    }

    fun updateNewTagText(value: String) {
        _uiState.update { it.copy(newTagText = value) }
    }

    fun addTag() {
        val raw = _uiState.value.newTagText.trim().removePrefix("#").lowercase()
        if (raw.isEmpty()) return
        val tokens = raw.split(Regex("[,\\s]+")).map { it.removePrefix("#").trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                tags = (state.tags + tokens).distinct(),
                newTagText = "",
            )
        }
    }

    fun removeTag(tag: String) {
        _uiState.update { state ->
            state.copy(tags = state.tags.filterNot { it == tag })
        }
    }

    fun setRemindAtMillis(millis: Long?) {
        _uiState.update { it.copy(remindAtMillis = millis) }
    }

    fun buildSnapshotCard(): ImpulsCard {
        val state = _uiState.value
        return ImpulsCard(
            id = state.cardId,
            syncId = state.syncId,
            captureId = state.captureId,
            type = state.type,
            title = state.title.trim().ifEmpty { state.type.labelRu },
            body = state.body.trim(),
            checklist = state.checklist,
            tags = state.tags,
            remindAtMillis = state.remindAtMillis,
            status = state.status,
            createdAtMillis = state.createdAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun save(onSaved: (savedCardId: Long, remindAtMillis: Long?) -> Unit) {
        val state = _uiState.value
        if (!state.canSave) return

        val pendingChecklistItem = state.newChecklistItemText.trim()
        val finalChecklist = if (pendingChecklistItem.isNotEmpty()) {
            state.checklist + ChecklistItem(text = pendingChecklistItem)
        } else {
            state.checklist
        }

        val pendingTag = state.newTagText.trim().removePrefix("#").lowercase()
        val finalTags = if (pendingTag.isNotEmpty()) {
            (state.tags + pendingTag).distinct()
        } else {
            state.tags
        }

        val effectiveTitle = state.title.trim().ifEmpty {
            state.body.trim().lineSequence().firstOrNull()?.take(80)
                ?: finalChecklist.firstOrNull()?.text?.take(80)
                ?: state.type.labelRu
        }

        val card = ImpulsCard(
            id = state.cardId,
            syncId = state.syncId,
            captureId = state.captureId,
            type = state.type,
            title = effectiveTitle,
            body = state.body.trim(),
            checklist = finalChecklist,
            tags = finalTags,
            remindAtMillis = state.remindAtMillis,
            status = state.status,
            createdAtMillis = state.createdAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
        )

        viewModelScope.launch {
            val savedId = repository.saveCard(card)
            onSaved(savedId, card.remindAtMillis)
        }
    }

    fun delete(onDeleted: (deletedCardId: Long) -> Unit) {
        val id = _uiState.value.cardId
        if (id <= 0L) {
            onDeleted(0L)
            return
        }
        viewModelScope.launch {
            repository.deleteCard(id)
            onDeleted(id)
        }
    }

    companion object {
        fun factory(
            repository: CardRepository,
            cardId: Long?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CardEditorViewModel(repository, cardId) as T
            }
        }
    }
}
