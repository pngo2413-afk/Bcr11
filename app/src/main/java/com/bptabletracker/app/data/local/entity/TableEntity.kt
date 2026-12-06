package com.bptabletracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tables")
data class TableEntity(
    @PrimaryKey
    val tableCode: String,
    val displayName: String,
    val isHidden: Boolean = false,
    val createdAt: Long,
    val lastUpdatedAt: Long,
    val lastObservedB: Int = 0,
    val lastObservedP: Int = 0,
    val lastObservedT: Int = 0,
    val lastSignature: String = ""
)
