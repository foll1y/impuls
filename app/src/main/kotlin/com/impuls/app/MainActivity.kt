package com.impuls.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.impuls.app.data.AiSettings
import com.impuls.app.notifications.ImpulsNotifications
import com.impuls.app.ui.theme.ImpulsTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingCardId = MutableStateFlow<Long?>(null)

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* handled passively */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleDeepLink(intent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ImpulsNotifications.hasNotificationPermission(this)
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = application as ImpulsApplication

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AiSettings(),
            )
            val cardToOpen by pendingCardId.collectAsStateWithLifecycle()
            ImpulsTheme(
                amoledDark = settings.amoledDark,
                accentTheme = settings.accentTheme,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    MainNavigation(
                        pendingCardId = cardToOpen,
                        onConsumePendingCardId = { pendingCardId.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val cardId = intent?.getLongExtra(EXTRA_OPEN_CARD_ID, -1L) ?: -1L
        if (cardId > 0L) {
            pendingCardId.value = cardId
            intent?.removeExtra(EXTRA_OPEN_CARD_ID)
        }
    }

    companion object {
        const val EXTRA_OPEN_CARD_ID = "extra_open_card_id"
    }
}
