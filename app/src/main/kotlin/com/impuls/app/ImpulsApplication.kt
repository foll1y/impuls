package com.impuls.app

import android.app.Application
import com.impuls.app.ai.GeminiNanoThoughtProcessor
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

class ImpulsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ImpulsNotifications.ensureChannels(this)
    }

    val database: ImpulsDatabase by lazy { ImpulsDatabase.getInstance(this) }

    val cloudSyncEngine: CloudSyncEngine by lazy { NoOpCloudSyncEngine() }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }

    val thoughtProcessor: ThoughtProcessor by lazy {
        GeminiThoughtProcessor(settingsRepository = settingsRepository)
    }

    val geminiNanoProcessor: GeminiNanoThoughtProcessor by lazy {
        GeminiNanoThoughtProcessor()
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
            onScheduleProcessing = {
                CaptureQueueScheduler.enqueue(this, requiresNetwork = false)
            },
        )
    }
}
