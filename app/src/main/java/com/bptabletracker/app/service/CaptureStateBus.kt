package com.bptabletracker.app.service

import com.bptabletracker.app.data.model.CaptureStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CaptureStateBus {
    private val _captureStatus = MutableStateFlow(CaptureStatus.STOPPED)
    val captureStatus: StateFlow<CaptureStatus> = _captureStatus.asStateFlow()

    private val _selectedTableCode = MutableStateFlow<String?>(null)
    val selectedTableCode: StateFlow<String?> = _selectedTableCode.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _lastErrorMessage = MutableStateFlow<String?>(null)
    val lastErrorMessage: StateFlow<String?> = _lastErrorMessage.asStateFlow()

    private val _lastScanTimestamp = MutableStateFlow<Long>(0L)
    val lastScanTimestamp: StateFlow<Long> = _lastScanTimestamp.asStateFlow()

    fun setCaptureStatus(status: CaptureStatus) {
        _captureStatus.value = status
    }

    fun selectTable(tableCode: String?) {
        _selectedTableCode.value = tableCode?.trim()?.uppercase()
    }

    fun setOverlayVisible(visible: Boolean) {
        _overlayVisible.value = visible
    }

    fun reportError(message: String?) {
        _lastErrorMessage.value = message
    }

    fun markScanCompleted(timestampMs: Long) {
        _lastScanTimestamp.value = timestampMs
    }
}
