package com.bptabletracker.app.data.model

data class TableSummary(
    val tableCode: String,
    val displayName: String,
    val isHidden: Boolean,
    val bCount: Int,
    val pCount: Int,
    val tCount: Int,
    val createdAt: Long,
    val lastUpdatedAt: Long
) {
    val totalRounds: Int get() = bCount + pCount + tCount

    // Historical occurrence ratios computed strictly from persisted Room records.
    // These are descriptive historical frequencies, not mathematical forecasts.
    val bPercent: Float get() = if (totalRounds == 0) 0f else (bCount * 100f) / totalRounds
    val pPercent: Float get() = if (totalRounds == 0) 0f else (pCount * 100f) / totalRounds
    val tPercent: Float get() = if (totalRounds == 0) 0f else (tCount * 100f) / totalRounds
}
