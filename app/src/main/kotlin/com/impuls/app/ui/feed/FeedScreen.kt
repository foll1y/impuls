package com.impuls.app.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.impuls.app.data.model.CardStatus
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    onCreateCard: () -> Unit,
    onOpenCard: (Long) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartVoiceCapture: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            FeedNavigationDrawer(
                state = state,
                onSelectFilter = { filter ->
                    viewModel.selectFilter(filter)
                    scope.launch { drawerState.close() }
                },
                onOpenQueue = {
                    scope.launch { drawerState.close() }
                    onOpenQueue()
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
            )
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                FeedHeader(
                    state = state,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenQueue = onOpenQueue,
                    onOpenSearch = { viewModel.setSearchActive(true) },
                    onCloseSearch = { viewModel.setSearchActive(false) },
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onOpenSettings = onOpenSettings,
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 84.dp),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (state.cards.isEmpty()) {
                    EmptyFeedState(
                        filter = state.selectedFilter,
                        hasQuery = state.searchQuery.isNotBlank(),
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 112.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = state.cards,
                            key = { it.id },
                        ) { card ->
                            SwipeableImpulsCard(
                                card = card,
                                onClick = { onOpenCard(card.id) },
                                onSwipeRight = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val previousStatus = card.status
                                    val nextStatus = if (previousStatus == CardStatus.DONE) {
                                        CardStatus.ACTIVE
                                    } else {
                                        CardStatus.DONE
                                    }
                                    viewModel.setCardStatus(card.id, nextStatus)
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val msg = if (nextStatus == CardStatus.DONE) {
                                            "Отмечено выполненным"
                                        } else {
                                            "Возвращено в активные"
                                        }
                                        val res = snackbarHostState.showSnackbar(
                                            message = msg,
                                            actionLabel = "Отменить",
                                            duration = SnackbarDuration.Short,
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.setCardStatus(card.id, previousStatus)
                                        }
                                    }
                                },
                                onSwipeLeft = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val previousStatus = card.status
                                    val nextStatus = if (previousStatus == CardStatus.ARCHIVED) {
                                        CardStatus.ACTIVE
                                    } else {
                                        CardStatus.ARCHIVED
                                    }
                                    viewModel.setCardStatus(card.id, nextStatus)
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val msg = if (nextStatus == CardStatus.ARCHIVED) {
                                            "Убрано в архив"
                                        } else {
                                            "Возвращено из архива"
                                        }
                                        val res = snackbarHostState.showSnackbar(
                                            message = msg,
                                            actionLabel = "Отменить",
                                            duration = SnackbarDuration.Short,
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.setCardStatus(card.id, previousStatus)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                FloatingCaptureDock(
                    onStartVoiceCapture = onStartVoiceCapture,
                    onCreateManualCard = onCreateCard,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp),
                )
            }
        }
    }
}
