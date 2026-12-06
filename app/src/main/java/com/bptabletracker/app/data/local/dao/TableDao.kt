package com.bptabletracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bptabletracker.app.data.local.entity.TableEntity
import com.bptabletracker.app.data.model.TableSummary
import kotlinx.coroutines.flow.Flow

@Dao
interface TableDao {
    @Query(
        """
        SELECT 
            t.tableCode AS tableCode,
            t.displayName AS displayName,
            t.isHidden AS isHidden,
            COALESCE(SUM(CASE WHEN r.result = 'B' THEN 1 ELSE 0 END), 0) AS bCount,
            COALESCE(SUM(CASE WHEN r.result = 'P' THEN 1 ELSE 0 END), 0) AS pCount,
            COALESCE(SUM(CASE WHEN r.result = 'T' THEN 1 ELSE 0 END), 0) AS tCount,
            t.createdAt AS createdAt,
            t.lastUpdatedAt AS lastUpdatedAt
        FROM tables t
        LEFT JOIN round_records r ON t.tableCode = r.tableCode
        GROUP BY t.tableCode
        ORDER BY t.lastUpdatedAt DESC
        """
    )
    fun observeAllTableSummaries(): Flow<List<TableSummary>>

    @Query("SELECT * FROM tables ORDER BY lastUpdatedAt DESC")
    suspend fun getAllTablesOnce(): List<TableEntity>

    @Query("SELECT * FROM tables WHERE tableCode = :tableCode LIMIT 1")
    suspend fun getTableByCode(tableCode: String): TableEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(table: TableEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(table: TableEntity)

    @Query("UPDATE tables SET displayName = :newName WHERE tableCode = :tableCode")
    suspend fun renameTable(tableCode: String, newName: String)

    @Query("UPDATE tables SET isHidden = :hidden WHERE tableCode = :tableCode")
    suspend fun setHidden(tableCode: String, hidden: Boolean)

    @Query(
        """
        UPDATE tables 
        SET lastUpdatedAt = :updatedAt,
            lastObservedB = :obsB,
            lastObservedP = :obsP,
            lastObservedT = :obsT,
            lastSignature = :signature
        WHERE tableCode = :tableCode
        """
    )
    suspend fun updateObservationState(
        tableCode: String,
        updatedAt: Long,
        obsB: Int,
        obsP: Int,
        obsT: Int,
        signature: String
    )

    @Query("UPDATE tables SET lastUpdatedAt = :updatedAt WHERE tableCode = :tableCode")
    suspend fun touchUpdatedAt(tableCode: String, updatedAt: Long)

    @Query("DELETE FROM tables WHERE tableCode = :tableCode")
    suspend fun deleteByCode(tableCode: String)

    @Query("DELETE FROM tables")
    suspend fun deleteAll()
}
