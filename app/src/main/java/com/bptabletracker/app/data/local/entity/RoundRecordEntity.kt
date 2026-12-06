package com.bptabletracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bptabletracker.app.data.model.BpResult

@Entity(
    tableName = "round_records",
    foreignKeys = [
        ForeignKey(
            entity = TableEntity::class,
            parentColumns = ["tableCode"],
            childColumns = ["tableCode"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tableCode"]),
        Index(value = ["capturedAt"])
    ]
)
data class RoundRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val tableCode: String,
    val result: BpResult,
    val sequenceIndex: Int,
    val rawOcrText: String,
    val capturedAt: Long,
    val isEdited: Boolean = false
)
