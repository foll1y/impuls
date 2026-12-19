package com.impuls.app.ui.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.impuls.app.data.CaptureRepository
import com.impuls.app.data.CardRepository
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.CardStatus
import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ImpulsCard
import com.impuls.app.data.model.ThoughtCapture
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class QueueViewModel(
    private val captureRepository: CaptureRepository,
    private val cardRepository: CardRepository,
) : ViewModel() {

    val captures: StateFlow<List<ThoughtCapture>> = captureRepository
        .observeCaptures()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun retry(captureId: Long) {
        viewModelScope.launch {
            captureRepository.retryCapture(captureId)
        }
    }

    fun delete(captureId: Long) {
        viewModelScope.launch {
            captureRepository.deleteCapture(captureId)
        }
    }

    fun convertToManualCard(capture: ThoughtCapture, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val raw = capture.rawText?.trim().orEmpty()
            val title = raw.lineSequence().firstOrNull()?.take(80).orEmpty().ifBlank {
                "Голосовая заметка"
            }
            val cardId = cardRepository.saveCard(
                ImpulsCard(
                    captureId = capture.id,
                    type = CardType.NOTE,
                    title = title,
                    body = raw,
                    status = CardStatus.ACTIVE,
                ),
            )
            captureRepository.markStatus(capture.id, CaptureStatus.DONE, null)
            onCreated(cardId)
        }
    }

    companion object {
        fun factory(
            captureRepository: CaptureRepository,
            cardRepository: CardRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return QueueViewModel(captureRepository, cardRepository) as T
            }
        }
    }
}
