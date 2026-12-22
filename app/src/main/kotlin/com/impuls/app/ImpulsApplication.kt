package com.impuls.app

import android.app.Application
import com.impuls.app.ai.GeminiThoughtProcessor
import com.impuls.app.ai.ThoughtProcessor
import com.impuls.app.data.CaptureRepository
import com.impuls.app.data.CardRepository
import com.impuls.app.data.RoomCaptureRepository
import com.impuls.app.data.RoomCardRepository
import com.impuls.app.data.SettingsRepository
import com.impuls.app.data.local.ImpulsDatabase
import com.impuls.app.notifications.ImpulsNotifications
import com.impuls.app.sync.CloudSyncEngine
import com.impuls.app.sync.NoOpCloudSyncEngine
import com.impuls.app.work.CaptureQueueScheduler
import com.impuls.app.work.MorningDigestScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ImpulsApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ImpulsNotifications.ensureChannels(this)
        appScope.launch {
            val settings = settingsRepository.getSettings()
            MorningDigestScheduler.updateSchedule(
                context = this@ImpulsApplication,
                enabled = settings.digestEnabled,
                hour = settings.digestHour,
                minute = settings.digestMinute,
                preserveExisting = true,
            )
        }
    }

    val database: ImpulsDatabase by lazy { ImpulsDatabase.getInstance(this) }

    val cloudSyncEngine: CloudSyncEngine by lazy { NoOpCloudSyncEngine() }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }

    val thoughtProcessor: ThoughtProcessor by lazy {
        GeminiThoughtProcessor(settingsRepository = settingsRepository)
    }

    val cardRepository: CardRepository by lazy {
        RoomCardRepository(
            cardDao = database.cardDao(),
            captureDao = database.captureDao(),
        )
    }

    val captureRepository: CaptureRepository by lazy {
        RoomCaptureRepository(
            captureDao = database.captureDao(),
            onScheduleProcessing = { CaptureQueueScheduler.enqueue(this) },
        )
    }
}
