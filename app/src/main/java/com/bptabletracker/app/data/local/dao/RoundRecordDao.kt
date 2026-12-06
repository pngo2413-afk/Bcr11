package com.bptabletracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bptabletracker.app.data.local.entity.RoundRecordEntity
import com.bptabletracker.app.data.model.BpResult
import kotlinx.coroutines.flow.Flow

@Dao
interface RoundRecordDao {
    @Query("SELECT * FROM round_records WHERE tableCode = :tableCode ORDER BY sequenceIndex ASC, id ASC")
    fun observeRecordsForTable(tableCode: String): Flow<List<RoundRecordEntity>>

    @Query("SELECT * FROM round_records WHERE tableCode = :tableCode ORDER BY sequenceIndex ASC, id ASC")
    suspend fun getRecordsForTableOnce(tableCode: String): List<RoundRecordEntity>

    @Query("SELECT * FROM round_records ORDER BY tableCode ASC, sequenceIndex ASC, id ASC")
    suspend fun getAllRecordsOnce(): List<RoundRecordEntity>

    @Query("SELECT COALESCE(MAX(sequenceIndex), 0) FROM round_records WHERE tableCode = :tableCode")
    suspend fun getMaxSequenceIndex(tableCode: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: RoundRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<RoundRecordEntity>)

    @Query("UPDATE round_records SET result = :newResult, isEdited = 1 WHERE id = :recordId")
    suspend fun updateResult(recordId: Long, newResult: BpResult)

    @Query("DELETE FROM round_records WHERE id = :recordId")
    suspend fun deleteById(recordId: Long)

    @Query("DELETE FROM round_records WHERE tableCode = :tableCode")
    suspend fun deleteAllForTable(tableCode: String)

    @Query("DELETE FROM round_records")
    suspend fun deleteAll()
}
