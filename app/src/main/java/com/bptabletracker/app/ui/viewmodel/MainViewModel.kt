package com.bptabletracker.app.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bptabletracker.app.BpTrackerApp
import com.bptabletracker.app.data.local.entity.RoundRecordEntity
import com.bptabletracker.app.data.model.BpResult
import com.bptabletracker.app.data.model.CaptureStatus
import com.bptabletracker.app.data.model.TableSummary
import com.bptabletracker.app.service.CaptureStateBus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as BpTrackerApp).repository

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showHiddenTables = MutableStateFlow(false)
    val showHiddenTables: StateFlow<Boolean> = _showHiddenTables.asStateFlow()

    private val _uiFeedbackMessage = MutableStateFlow<String?>(null)
    val uiFeedbackMessage: StateFlow<String?> = _uiFeedbackMessage.asStateFlow()

    val captureStatus: StateFlow<CaptureStatus> = CaptureStateBus.captureStatus
    val overlayVisible: StateFlow<Boolean> = CaptureStateBus.overlayVisible
    val captureError: StateFlow<String?> = CaptureStateBus.lastErrorMessage
    val selectedTableCode: StateFlow<String?> = CaptureStateBus.selectedTableCode

    val realTimeClock: StateFlow<String> = flow {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) {
            emit(formatter.format(Date()))
            delay(1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "--:--:--")

    val allTables: StateFlow<List<TableSummary>> = repository.observeAllTableSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredTables: StateFlow<List<TableSummary>> = combine(
        allTables,
        _searchQuery,
        _showHiddenTables
    ) { tables, query, showHidden ->
        val cleanQuery = query.trim().lowercase()
        tables.filter { t ->
            val hiddenMatch = showHidden || !t.isHidden
            val queryMatch = cleanQuery.isEmpty() ||
                t.tableCode.lowercase().contains(cleanQuery) ||
                t.displayName.lowercase().contains(cleanQuery)
            hiddenMatch && queryMatch
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeTable: StateFlow<TableSummary?> = combine(
        allTables,
        selectedTableCode
    ) { tables, code ->
        tables.firstOrNull { it.tableCode == code } ?: tables.firstOrNull { !it.isHidden }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeTableRecords: StateFlow<List<RoundRecordEntity>> = activeTable
        .flatMapLatest { table ->
            if (table == null) {
                flowOf(emptyList())
            } else {
                repository.observeRecordsForTable(table.tableCode)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTable(tableCode: String) {
        CaptureStateBus.selectTable(tableCode)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleShowHidden() {
        _showHiddenTables.value = !_showHiddenTables.value
    }

    fun clearFeedback() {
        _uiFeedbackMessage.value = null
    }

    fun clearCaptureError() {
        CaptureStateBus.reportError(null)
    }

    fun renameTable(tableCode: String, newName: String) {
        viewModelScope.launch {
            repository.renameTable(tableCode, newName)
            _uiFeedbackMessage.value = "Đã đổi tên bàn $tableCode"
        }
    }

    fun setTableHidden(tableCode: String, hidden: Boolean) {
        viewModelScope.launch {
            repository.setTableHidden(tableCode, hidden)
            _uiFeedbackMessage.value = if (hidden) "Đã ẩn bàn $tableCode" else "Đã hiện lại bàn $tableCode"
        }
    }

    fun clearTableHistory(tableCode: String) {
        viewModelScope.launch {
            repository.clearTableHistory(tableCode, System.currentTimeMillis())
            _uiFeedbackMessage.value = "Đã xóa lịch sử của bàn $tableCode"
        }
    }

    fun deleteTable(tableCode: String) {
        viewModelScope.launch {
            repository.deleteTable(tableCode)
            if (CaptureStateBus.selectedTableCode.value == tableCode) {
                CaptureStateBus.selectTable(null)
            }
            _uiFeedbackMessage.value = "Đã xóa bàn $tableCode"
        }
    }

    fun correctRecordResult(recordId: Long, tableCode: String, newResult: BpResult) {
        viewModelScope.launch {
            repository.correctRecordResult(recordId, tableCode, newResult, System.currentTimeMillis())
            _uiFeedbackMessage.value = "Đã sửa kết quả OCR thành ${newResult.code}"
        }
    }

    fun deleteRecord(recordId: Long, tableCode: String) {
        viewModelScope.launch {
            repository.deleteRecord(recordId, tableCode, System.currentTimeMillis())
            _uiFeedbackMessage.value = "Đã xóa ván vừa chọn"
        }
    }

    fun addManualRound(tableCode: String, result: BpResult) {
        viewModelScope.launch {
            repository.addManualRound(tableCode, result, System.currentTimeMillis())
        }
    }

    fun createAndSelectTable(rawCode: String) {
        val clean = rawCode.trim().uppercase()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.ensureTableExists(clean, System.currentTimeMillis())
            CaptureStateBus.selectTable(clean)
            _uiFeedbackMessage.value = "Đã thêm bàn $clean"
        }
    }

    fun exportCsvToUri(uri: Uri, tableCodeFilter: String?) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.use { out ->
                    repository.exportCsvToStream(out, tableCodeFilter)
                }
                _uiFeedbackMessage.value = "Xuất CSV thành công"
            } catch (e: Exception) {
                _uiFeedbackMessage.value = "Lỗi xuất CSV: ${e.message}"
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.use { out ->
                    repository.exportJsonBackupToStream(out)
                }
                _uiFeedbackMessage.value = "Sao lưu dữ liệu thành công"
            } catch (e: Exception) {
                _uiFeedbackMessage.value = "Lỗi sao lưu: ${e.message}"
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val count = resolver.openInputStream(uri)?.use { input ->
                    repository.restoreJsonBackupFromStream(input)
                } ?: 0
                _uiFeedbackMessage.value = "Khôi phục thành công $count bản ghi"
            } catch (e: Exception) {
                _uiFeedbackMessage.value = "Lỗi khôi phục: ${e.message}"
            }
        }
    }
}
