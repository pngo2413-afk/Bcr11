package com.bptabletracker.app.data.local

import androidx.room.TypeConverter
import com.bptabletracker.app.data.model.BpResult

class Converters {
    @TypeConverter
    fun fromBpResult(value: BpResult): String = value.name

    @TypeConverter
    fun toBpResult(value: String): BpResult = BpResult.valueOf(value)
}
