package com.bptabletracker.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.bptabletracker.app.data.local.dao.RoundRecordDao
import com.bptabletracker.app.data.local.dao.TableDao
import com.bptabletracker.app.data.local.entity.RoundRecordEntity
import com.bptabletracker.app.data.local.entity.TableEntity

@Database(
    entities = [TableEntity::class, RoundRecordEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tableDao(): TableDao
    abstract fun roundRecordDao(): RoundRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bp_table_tracker.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
