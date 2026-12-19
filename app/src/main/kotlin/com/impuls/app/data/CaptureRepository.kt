package com.impuls.app.data

import com.impuls.app.data.local.CaptureDao
import com.impuls.app.data.local.toDomain
import com.impuls.app.data.local.toEntity
import com.impuls.app.data.model.CaptureInputType
import com.impuls.app.data.model.CaptureStatus
import com.impuls.app.data.model.ThoughtCapture
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

interface CaptureRepository {
    fun observeCaptures(): Flow<List<ThoughtCapture>>
    fun observeActiveQueueCount(): Flow<Int>
    suspend fun enqueueAudio(audioFilePath: String): Long
    suspend fun enqueueText(rawText: String): Long
    suspend fun enqueueImage(imageFilePath: String, caption: String? = null): Long
    suspend fun markStatus(id: Long, status: CaptureStatus, errorMessage: String? = null)
    suspend fun retryCapture(id: Long)
    suspend fun retryAllFailed()
    suspend fun triggerProcessing()
    suspend fun deleteCapture(id: Long)
}

class RoomCaptureRepository(
    private val captureDao: CaptureDao,
    private val onScheduleProcessing: () -> Unit,
) : CaptureRepository {

    override fun observeCaptures(): Flow<List<ThoughtCapture>> =
        captureDao.observeAllCaptures().map { list -> list.map { it.toDomain() } }

    override fun observeActiveQueueCount(): Flow<Int> =
        captureDao.observeActiveQueueCount()

    override suspend fun enqueueAudio(audioFilePath: String): Long {
        val capture = ThoughtCapture(
            inputType = CaptureInputType.AUDIO,
            audioFilePath = audioFilePath,
            status = CaptureStatus.PENDING,
            createdAtMillis = System.currentTimeMillis(),
        )
        val id = captureDao.insert(capture.toEntity())
        onScheduleProcessing()
        return id
    }

    override suspend fun enqueueText(rawText: String): Long {
        val capture = ThoughtCapture(
            inputType = CaptureInputType.TEXT,
            rawText = rawText.trim(),
            status = CaptureStatus.PENDING,
            createdAtMillis = System.currentTimeMillis(),
        )
        val id = captureDao.insert(capture.toEntity())
        onScheduleProcessing()
        return id
    }

    override suspend fun enqueueImage(imageFilePath: String, caption: String?): Long {
        val capture = ThoughtCapture(
            inputType = CaptureInputType.IMAGE,
            imageFilePath = imageFilePath,
            rawText = caption?.trim()?.takeIf { it.isNotEmpty() },
            status = CaptureStatus.PENDING,
            createdAtMillis = System.currentTimeMillis(),
        )
        val id = captureDao.insert(capture.toEntity())
        onScheduleProcessing()
        return id
    }

    override suspend fun markStatus(id: Long, status: CaptureStatus, errorMessage: String?) {
        captureDao.updateStatus(id, status.name, errorMessage)
    }

    override suspend fun retryCapture(id: Long) {
        captureDao.updateStatus(id, CaptureStatus.PENDING.name, null)
        onScheduleProcessing()
    }

    override suspend fun retryAllFailed() {
        captureDao.resetAllFailedToPending()
        onScheduleProcessing()
    }

    override suspend fun triggerProcessing() {
        onScheduleProcessing()
    }

    override suspend fun deleteCapture(id: Long) {
        val existing = captureDao.getById(id)
        captureDao.deleteById(id)
        existing?.audioFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        existing?.imageFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
    }
}
