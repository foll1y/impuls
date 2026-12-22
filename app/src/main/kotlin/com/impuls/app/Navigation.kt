package com.impuls.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.impuls.app.ui.capture.CaptureActivity
import com.impuls.app.ui.editor.CardEditorScreen
import com.impuls.app.ui.editor.CardEditorViewModel
import com.impuls.app.ui.feed.FeedScreen
import com.impuls.app.ui.feed.FeedViewModel
import com.impuls.app.ui.queue.QueueScreen
import com.impuls.app.ui.queue.QueueViewModel
import com.impuls.app.ui.settings.SettingsScreen
import com.impuls.app.ui.settings.SettingsViewModel

@Composable
fun MainNavigation(
    pendingCardId: Long? = null,
    onConsumePendingCardId: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as ImpulsApplication
    val backStack = rememberNavBackStack(FeedRoute)

    LaunchedEffect(pendingCardId) {
        val cardId = pendingCardId
        if (cardId != null && cardId > 0L) {
            val top = backStack.lastOrNull()
            if (top !is EditorRoute || top.cardId != cardId) {
                backStack.add(EditorRoute(cardId = cardId))
            }
            onConsumePendingCardId()
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<FeedRoute> {
                val vm: FeedViewModel = viewModel(
                    factory = FeedViewModel.factory(app.cardRepository),
                )
                FeedScreen(
                    viewModel = vm,
                    onCreateCard = { backStack.add(EditorRoute(cardId = null)) },
                    onOpenCard = { cardId -> backStack.add(EditorRoute(cardId = cardId)) },
                    onOpenQueue = { backStack.add(QueueRoute) },
                    onOpenSettings = { backStack.add(SettingsRoute) },
                    onStartVoiceCapture = {
                        context.startActivity(
                            CaptureActivity.createIntent(context, CaptureActivity.MODE_VOICE),
                        )
                    },
                )
            }
            entry<EditorRoute> { route ->
                val vm: CardEditorViewModel = viewModel(
                    factory = CardEditorViewModel.factory(app.cardRepository, route.cardId),
                )
                CardEditorScreen(
                    viewModel = vm,
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<QueueRoute> {
                val vm: QueueViewModel = viewModel(
                    factory = QueueViewModel.factory(app.captureRepository, app.cardRepository),
                )
                QueueScreen(
                    viewModel = vm,
                    onBack = { backStack.removeLastOrNull() },
                    onStartVoiceCapture = {
                        context.startActivity(
                            CaptureActivity.createIntent(context, CaptureActivity.MODE_VOICE),
                        )
                    },
                    onOpenCard = { cardId -> backStack.add(EditorRoute(cardId = cardId)) },
                )
            }
            entry<SettingsRoute> {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(
                        settingsRepository = app.settingsRepository,
                        thoughtProcessor = app.thoughtProcessor,
                        captureRepository = app.captureRepository,
                        cardRepository = app.cardRepository,
                    ),
                )
                SettingsScreen(
                    viewModel = vm,
                    onBack = { backStack.removeLastOrNull() },
                )
            }
        },
    )
}
