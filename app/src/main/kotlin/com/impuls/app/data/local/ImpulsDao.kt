package com.impuls.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CardEntity?>

    @Query("SELECT * FROM cards WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CardEntity?

    @Query("SELECT * FROM cards WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): CardEntity?

    @Query("SELECT * FROM cards WHERE remindAtMillis IS NOT NULL AND remindAtMillis > :nowMillis AND status NOT IN ('DONE', 'ARCHIVED')")
    suspend fun getUpcomingReminders(nowMillis: Long): List<CardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: CardEntity): Long

    @Query("UPDATE cards SET status = :status, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, updatedAtMillis: Long)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CaptureDao {
    @Query("SELECT * FROM captures ORDER BY createdAtMillis DESC")
    fun observeAllCaptures(): Flow<List<CaptureEntity>>

    @Query("SELECT * FROM captures WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CaptureEntity?

    @Query("SELECT * FROM captures WHERE status = 'PENDING' ORDER BY createdAtMillis ASC")
    suspend fun getPendingCaptures(): List<CaptureEntity>

    @Query("SELECT COUNT(*) FROM captures WHERE status IN ('PENDING', 'PROCESSING', 'FAILED')")
    fun observeActiveQueueCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(capture: CaptureEntity): Long

    @Query("UPDATE captures SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String?)

    @Query("UPDATE captures SET rawText = :rawText, status = :status, errorMessage = NULL WHERE id = :id")
    suspend fun updateTranscriptAndStatus(id: Long, rawText: String?, status: String)

    @Query("UPDATE captures SET status = 'PENDING', errorMessage = NULL WHERE status = 'FAILED'")
    suspend fun resetAllFailedToPending()

    @Query("UPDATE captures SET status = 'PENDING', errorMessage = NULL WHERE status = 'PROCESSING'")
    suspend fun resetStuckProcessingToPending()

    @Query("SELECT * FROM captures WHERE status = 'DONE' AND createdAtMillis < :cutoffMillis")
    suspend fun getOldDoneCaptures(cutoffMillis: Long): List<CaptureEntity>

    @Query("DELETE FROM captures WHERE status = 'DONE' AND createdAtMillis < :cutoffMillis")
    suspend fun deleteOldDoneCaptures(cutoffMillis: Long)

    @Query("DELETE FROM captures WHERE id = :id")
    suspend fun deleteById(id: Long)
}
