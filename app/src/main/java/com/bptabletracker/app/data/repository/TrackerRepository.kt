package com.bptabletracker.app.data.repository

import androidx.room.withTransaction
import com.bptabletracker.app.data.local.AppDatabase
import com.bptabletracker.app.data.local.entity.RoundRecordEntity
import com.bptabletracker.app.data.local.entity.TableEntity
import com.bptabletracker.app.data.model.BpResult
import com.bptabletracker.app.data.model.TableSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TrackerRepository(private val db: AppDatabase) {

    private val tableDao = db.tableDao()
    private val recordDao = db.roundRecordDao()

    fun observeAllTableSummaries(): Flow<List<TableSummary>> =
        tableDao.observeAllTableSummaries()

    fun observeRecordsForTable(tableCode: String): Flow<List<RoundRecordEntity>> =
        recordDao.observeRecordsForTable(tableCode)

    suspend fun getTableByCode(tableCode: String): TableEntity? =
        tableDao.getTableByCode(tableCode)

    /**
     * Automatically registers a new table code if absent, or resumes an existing one
     * without ever merging data across distinct table codes.
     */
    suspend fun ensureTableExists(tableCode: String, nowMs: Long): TableEntity {
        val normalized = tableCode.trim().uppercase()
        return db.withTransaction {
            val existing = tableDao.getTableByCode(normalized)
            if (existing != null) {
                existing
            } else {
                val created = TableEntity(
                    tableCode = normalized,
                    displayName = normalized,
                    isHidden = false,
                    createdAt = nowMs,
                    lastUpdatedAt = nowMs
                )
                tableDao.insertIfAbsent(created)
                created
            }
        }
    }

    /**
     * Persists one or more newly detected rounds for a specific tableCode and updates
     * the observed lobby counters for future anti-duplicate delta tracking.
     */
    suspend fun appendDetectedRounds(
        tableCode: String,
        rounds: List<BpResult>,
        rawOcrText: String,
        observedB: Int,
        observedP: Int,
        observedT: Int,
        signature: String,
        capturedAt: Long
    ) {
        val normalized = tableCode.trim().uppercase()
        db.withTransaction {
            val existing = tableDao.getTableByCode(normalized)
            if (existing == null) {
                tableDao.insertIfAbsent(
                    TableEntity(
                        tableCode = normalized,
                        displayName = normalized,
                        isHidden = false,
                        createdAt = capturedAt,
                        lastUpdatedAt = capturedAt,
                        lastObservedB = observedB,
                        lastObservedP = observedP,
                        lastObservedT = observedT,
                        lastSignature = signature
                    )
                )
            }

            if (rounds.isNotEmpty()) {
                var nextSeq = recordDao.getMaxSequenceIndex(normalized) + 1
                val entities = rounds.map { result ->
                    RoundRecordEntity(
                        tableCode = normalized,
                        result = result,
                        sequenceIndex = nextSeq++,
                        rawOcrText = rawOcrText.take(300),
                        capturedAt = capturedAt,
                        isEdited = false
                    )
                }
                recordDao.insertAll(entities)
            }

            tableDao.updateObservationState(
                tableCode = normalized,
                updatedAt = capturedAt,
                obsB = observedB,
                obsP = observedP,
                obsT = observedT,
                signature = signature
            )
        }
    }

    suspend fun addManualRound(tableCode: String, result: BpResult, nowMs: Long) {
        val normalized = tableCode.trim().uppercase()
        db.withTransaction {
            ensureTableExists(normalized, nowMs)
            val nextSeq = recordDao.getMaxSequenceIndex(normalized) + 1
            recordDao.insert(
                RoundRecordEntity(
                    tableCode = normalized,
                    result = result,
                    sequenceIndex = nextSeq,
                    rawOcrText = "MANUAL_ENTRY",
                    capturedAt = nowMs,
                    isEdited = true
                )
            )
            tableDao.touchUpdatedAt(normalized, nowMs)
        }
    }

    suspend fun correctRecordResult(recordId: Long, tableCode: String, newResult: BpResult, nowMs: Long) {
        db.withTransaction {
            recordDao.updateResult(recordId, newResult)
            tableDao.touchUpdatedAt(tableCode, nowMs)
        }
    }

    suspend fun deleteRecord(recordId: Long, tableCode: String, nowMs: Long) {
        db.withTransaction {
            recordDao.deleteById(recordId)
            tableDao.touchUpdatedAt(tableCode, nowMs)
        }
    }

    suspend fun renameTable(tableCode: String, newName: String) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            tableDao.renameTable(tableCode, clean)
        }
    }

    suspend fun setTableHidden(tableCode: String, hidden: Boolean) {
        tableDao.setHidden(tableCode, hidden)
    }

    suspend fun clearTableHistory(tableCode: String, nowMs: Long) {
        db.withTransaction {
            recordDao.deleteAllForTable(tableCode)
            tableDao.updateObservationState(
                tableCode = tableCode,
                updatedAt = nowMs,
                obsB = 0,
                obsP = 0,
                obsT = 0,
                signature = ""
            )
        }
    }

    suspend fun deleteTable(tableCode: String) {
        tableDao.deleteByCode(tableCode)
    }

    suspend fun exportCsvToStream(outputStream: OutputStream, tableCodeFilter: String? = null) {
        withContext(Dispatchers.IO) {
            val tables = tableDao.getAllTablesOnce().associateBy { it.tableCode }
            val records = if (tableCodeFilter != null) {
                recordDao.getRecordsForTableOnce(tableCodeFilter)
            } else {
                recordDao.getAllRecordsOnce()
            }

            val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                writer.appendLine("table_code,display_name,sequence_index,result,captured_at_iso,is_edited,raw_ocr_text")
                for (rec in records) {
                    val displayName = tables[rec.tableCode]?.displayName ?: rec.tableCode
                    val timeStr = dateFormatter.format(Date(rec.capturedAt))
                    writer.appendLine(
                        listOf(
                            csvEscape(rec.tableCode),
                            csvEscape(displayName),
                            rec.sequenceIndex.toString(),
                            rec.result.code,
                            csvEscape(timeStr),
                            rec.isEdited.toString(),
                            csvEscape(rec.rawOcrText)
                        ).joinToString(",")
                    )
                }
                writer.flush()
            }
        }
    }

    suspend fun exportJsonBackupToStream(outputStream: OutputStream) {
        withContext(Dispatchers.IO) {
            val tables = tableDao.getAllTablesOnce()
            val records = recordDao.getAllRecordsOnce()

            val root = JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAt", System.currentTimeMillis())
                put("app", "BPTableTracker")

                val tablesArr = JSONArray()
                for (t in tables) {
                    tablesArr.put(
                        JSONObject().apply {
                            put("tableCode", t.tableCode)
                            put("displayName", t.displayName)
                            put("isHidden", t.isHidden)
                            put("createdAt", t.createdAt)
                            put("lastUpdatedAt", t.lastUpdatedAt)
                            put("lastObservedB", t.lastObservedB)
                            put("lastObservedP", t.lastObservedP)
                            put("lastObservedT", t.lastObservedT)
                            put("lastSignature", t.lastSignature)
                        }
                    )
                }
                put("tables", tablesArr)

                val recArr = JSONArray()
                for (r in records) {
                    recArr.put(
                        JSONObject().apply {
                            put("tableCode", r.tableCode)
                            put("result", r.result.name)
                            put("sequenceIndex", r.sequenceIndex)
                            put("rawOcrText", r.rawOcrText)
                            put("capturedAt", r.capturedAt)
                            put("isEdited", r.isEdited)
                        }
                    )
                }
                put("records", recArr)
            }

            OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                writer.write(root.toString(2))
                writer.flush()
            }
        }
    }

    suspend fun restoreJsonBackupFromStream(inputStream: InputStream): Int {
        return withContext(Dispatchers.IO) {
            val jsonText = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val root = JSONObject(jsonText)
            val tablesArr = root.getJSONArray("tables")
            val recordsArr = root.getJSONArray("records")

            val parsedTables = mutableListOf<TableEntity>()
            for (i in 0 until tablesArr.length()) {
                val obj = tablesArr.getJSONObject(i)
                parsedTables.add(
                    TableEntity(
                        tableCode = obj.getString("tableCode").trim().uppercase(),
                        displayName = obj.optString("displayName", obj.getString("tableCode")),
                        isHidden = obj.optBoolean("isHidden", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        lastUpdatedAt = obj.optLong("lastUpdatedAt", System.currentTimeMillis()),
                        lastObservedB = obj.optInt("lastObservedB", 0),
                        lastObservedP = obj.optInt("lastObservedP", 0),
                        lastObservedT = obj.optInt("lastObservedT", 0),
                        lastSignature = obj.optString("lastSignature", "")
                    )
                )
            }

            val parsedRecords = mutableListOf<RoundRecordEntity>()
            for (i in 0 until recordsArr.length()) {
                val obj = recordsArr.getJSONObject(i)
                val res = BpResult.fromCode(obj.getString("result")) ?: continue
                parsedRecords.add(
                    RoundRecordEntity(
                        tableCode = obj.getString("tableCode").trim().uppercase(),
                        result = res,
                        sequenceIndex = obj.optInt("sequenceIndex", i + 1),
                        rawOcrText = obj.optString("rawOcrText", "RESTORED"),
                        capturedAt = obj.optLong("capturedAt", System.currentTimeMillis()),
                        isEdited = obj.optBoolean("isEdited", false)
                    )
                )
            }

            db.withTransaction {
                recordDao.deleteAll()
                tableDao.deleteAll()
                for (t in parsedTables) {
                    tableDao.upsert(t)
                }
                if (parsedRecords.isNotEmpty()) {
                    recordDao.insertAll(parsedRecords)
                }
            }
            parsedRecords.size
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
