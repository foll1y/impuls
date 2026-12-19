package com.impuls.app.sync

import com.impuls.app.data.model.ImpulsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface CloudSyncState {
    data object Disabled : CloudSyncState
    data object Idle : CloudSyncState
    data object Syncing : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

/**
 * Abstraction for future Firebase Firestore cloud sync.
 * Local Room DB remains the single source of truth (Offline-First);
 * cards are matched across devices using [ImpulsCard.syncId] + [ImpulsCard.updatedAtMillis].
 */
interface CloudSyncEngine {
    val state: Flow<CloudSyncState>
    val isSignedIn: Boolean

    suspend fun pushCard(card: ImpulsCard)
    suspend fun deleteCard(syncId: String)
    suspend fun syncAll(): Result<Int>
}

class NoOpCloudSyncEngine : CloudSyncEngine {
    private val _state = MutableStateFlow<CloudSyncState>(CloudSyncState.Disabled)
    override val state: Flow<CloudSyncState> = _state.asStateFlow()
    override val isSignedIn: Boolean = false

    override suspend fun pushCard(card: ImpulsCard) = Unit
    override suspend fun deleteCard(syncId: String) = Unit
    override suspend fun syncAll(): Result<Int> = Result.success(0)
}
