package com.bptabletracker.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bptabletracker.app.data.local.entity.RoundRecordEntity
import com.bptabletracker.app.data.model.BpResult
import com.bptabletracker.app.data.model.CaptureStatus
import com.bptabletracker.app.data.model.TableSummary
import com.bptabletracker.app.ui.theme.BgSlate
import com.bptabletracker.app.ui.theme.BorderHairline
import com.bptabletracker.app.ui.theme.ClockDigitalGreen
import com.bptabletracker.app.ui.theme.ColorBankerRed
import com.bptabletracker.app.ui.theme.ColorPlayerGreen
import com.bptabletracker.app.ui.theme.ColorTieTextDark
import com.bptabletracker.app.ui.theme.ColorTieYellow
import com.bptabletracker.app.ui.theme.StatusLiveGreen
import com.bptabletracker.app.ui.theme.StatusPausedAmber
import com.bptabletracker.app.ui.theme.StatusStoppedSlate
import com.bptabletracker.app.ui.theme.SurfaceDark
import com.bptabletracker.app.ui.theme.SurfaceElevated
import com.bptabletracker.app.ui.theme.TextMuted
import com.bptabletracker.app.ui.theme.TextPrimary
import com.bptabletracker.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onStartCaptureClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onStopCaptureClick: () -> Unit,
    onToggleOverlayClick: () -> Unit,
    onExportCsvClick: (String?) -> Unit,
    onBackupJsonClick: () -> Unit,
    onRestoreJsonClick: () -> Unit
) {
    val status by viewModel.captureStatus.collectAsStateWithLifecycle()
    val clockText by viewModel.realTimeClock.collectAsStateWithLifecycle()
    val overlayVisible by viewModel.overlayVisible.collectAsStateWithLifecycle()
    val tables by viewModel.filteredTables.collectAsStateWithLifecycle()
    val activeTable by viewModel.activeTable.collectAsStateWithLifecycle()
    val records by viewModel.activeTableRecords.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val showHidden by viewModel.showHiddenTables.collectAsStateWithLifecycle()
    val captureError by viewModel.captureError.collectAsStateWithLifecycle()
    val feedback by viewModel.uiFeedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var editingRecord by remember { mutableStateOf<RoundRecordEntity?>(null) }
    var renamingTable by remember { mutableStateOf<TableSummary?>(null) }
    var confirmingDeleteTable by remember { mutableStateOf<TableSummary?>(null) }
    var showAddTableDialog by remember { mutableStateOf(false) }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        containerColor = BgSlate,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceDark,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = "B/P TABLE TRACKER",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "OCR Cục Bộ · Không Giới Hạn Mã Bàn",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = clockText,
                            color = ClockDigitalGreen,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusIndicatorChip(status = status)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!captureError.isNullOrBlank()) {
                item {
                    ErrorBanner(
                        message = captureError!!,
                        onDismiss = { viewModel.clearCaptureError() }
                    )
                }
            }

            // 1. Live Capture Controls & Overlay Switch
            item {
                CaptureControlPanel(
                    status = status,
                    overlayVisible = overlayVisible,
                    onStart = onStartCaptureClick,
                    onPauseResume = onPauseResumeClick,
                    onStop = onStopCaptureClick,
                    onToggleOverlay = onToggleOverlayClick
                )
            }

            // 2. Dynamic Unlimited Table Discovery Bar + Search
            item {
                DynamicTableSelectorSection(
                    tables = tables,
                    activeTableCode = activeTable?.tableCode,
                    searchQuery = searchQuery,
                    showHidden = showHidden,
                    onSearchChange = viewModel::setSearchQuery,
                    onToggleShowHidden = viewModel::toggleShowHidden,
                    onSelectTable = viewModel::selectTable,
                    onOpenAddTable = { showAddTableDialog = true }
                )
            }

            // 3. Per-table B/P/T Statistics Card (Red B, Green P, Yellow T + Real Historical %)
            item {
                if (activeTable == null) {
                    EmptyTableStateCard(onStartCaptureClick = onStartCaptureClick)
                } else {
                    ActiveTableStatsCard(
                        table = activeTable!!,
                        records = records,
                        onRename = { renamingTable = activeTable },
                        onToggleHidden = {
                            viewModel.setTableHidden(activeTable!!.tableCode, !activeTable!!.isHidden)
                        },
                        onClearHistory = { viewModel.clearTableHistory(activeTable!!.tableCode) },
                        onDeleteTable = { confirmingDeleteTable = activeTable },
                        onAddManualRound = { res -> viewModel.addManualRound(activeTable!!.tableCode, res) }
                    )
                }
            }

            // 4. Data Export & Backup Bar (CSV, JSON Backup, Restore)
            item {
                DataManagementRow(
                    activeTableCode = activeTable?.tableCode,
                    onExportCsv = { onExportCsvClick(activeTable?.tableCode) },
                    onBackupJson = onBackupJsonClick,
                    onRestoreJson = onRestoreJsonClick
                )
            }

            // 5. Recent OCR History List (Tap any row to correct OCR errors)
            if (activeTable != null) {
                item {
                    Text(
                        text = "Lịch sử ván đã nhận diện (${records.size}) · Nhấn để sửa OCR sai",
                        color = TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (records.isEmpty()) {
                    item {
                        Text(
                            text = "Chưa có ván nào được ghi nhận cho bàn ${activeTable!!.displayName}.",
                            color = TextMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(
                        items = records.asReversed().take(60),
                        key = { it.id }
                    ) { record ->
                        RoundHistoryRow(
                            record = record,
                            onEditClick = { editingRecord = record },
                            onDeleteClick = { viewModel.deleteRecord(record.id, record.tableCode) }
                        )
                    }
                }
            }
        }
    }

    // OCR Correction Dialog
    editingRecord?.let { rec ->
        EditOcrRecordDialog(
            record = rec,
            onDismiss = { editingRecord = null },
            onSelectResult = { newResult ->
                viewModel.correctRecordResult(rec.id, rec.tableCode, newResult)
                editingRecord = null
            }
        )
    }

    // Rename Table Dialog
    renamingTable?.let { tbl ->
        RenameTableDialog(
            table = tbl,
            onDismiss = { renamingTable = null },
            onConfirm = { newName ->
                viewModel.renameTable(tbl.tableCode, newName)
                renamingTable = null
            }
        )
    }

    // Confirm Delete Table Dialog
    confirmingDeleteTable?.let { tbl ->
        AlertDialog(
            onDismissRequest = { confirmingDeleteTable = null },
            title = { Text("Xóa bàn ${tbl.displayName}?") },
            text = { Text("Toàn bộ lịch sử (${tbl.totalRounds} ván) của bàn ${tbl.tableCode} sẽ bị xóa vĩnh viễn khỏi Room Database.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ColorBankerRed),
                    onClick = {
                        viewModel.deleteTable(tbl.tableCode)
                        confirmingDeleteTable = null
                    }
                ) {
                    Text("Xóa vĩnh viễn")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDeleteTable = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Manual Table Add Dialog (optional helper for custom table code)
    if (showAddTableDialog) {
        AddTableCodeDialog(
            onDismiss = { showAddTableDialog = false },
            onAdd = { code ->
                viewModel.createAndSelectTable(code)
                showAddTableDialog = false
            }
        )
    }
}

@Composable
private fun StatusIndicatorChip(status: CaptureStatus) {
    val bg = when (status) {
        CaptureStatus.LIVE -> StatusLiveGreen
        CaptureStatus.PAUSED -> StatusPausedAmber
        CaptureStatus.STOPPED -> StatusStoppedSlate
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg.copy(alpha = 0.2f))
            .border(1.dp, bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = status.label,
            color = bg,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ColorBankerRed.copy(alpha = 0.16f))
            .border(1.dp, ColorBankerRed, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = message,
            color = Color(0xFFFCA5A5),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Đóng lỗi", tint = Color.White)
        }
    }
}

@Composable
private fun CaptureControlPanel(
    status: CaptureStatus,
    overlayVisible: Boolean,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStart,
                    enabled = status == CaptureStatus.STOPPED,
                    colors = ButtonDefaults.buttonColors(containerColor = ColorPlayerGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bắt đầu", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                Button(
                    onClick = onPauseResume,
                    enabled = status != CaptureStatus.STOPPED,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusPausedAmber),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (status == CaptureStatus.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (status == CaptureStatus.PAUSED) "Tiếp tục" else "Tạm dừng",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onStop,
                    enabled = status != CaptureStatus.STOPPED,
                    colors = ButtonDefaults.buttonColors(containerColor = ColorBankerRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dừng", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onToggleOverlay,
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderHairline)
            ) {
                Icon(Icons.Default.Layers, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (overlayVisible) "Đóng Cửa Sổ Nổi Overlay" else "Bật Cửa Sổ Nổi Overlay Trên Ứng Dụng Khác",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun DynamicTableSelectorSection(
    tables: List<TableSummary>,
    activeTableCode: String?,
    searchQuery: String,
    showHidden: Boolean,
    onSearchChange: (String) -> Unit,
    onToggleShowHidden: () -> Unit,
    onSelectTable: (String) -> Unit,
    onOpenAddTable: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Tìm mã bàn (C05, 08, A102...)", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onToggleShowHidden) {
                Icon(
                    imageVector = if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "Hiện/Ẩn bàn đã ẩn",
                    tint = if (showHidden) ClockDigitalGreen else TextMuted
                )
            }
            IconButton(onClick = onOpenAddTable) {
                Icon(Icons.Default.Add, contentDescription = "Thêm bàn thủ công", tint = TextPrimary)
            }
        }

        if (tables.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tables, key = { it.tableCode }) { table ->
                    val selected = table.tableCode == activeTableCode
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) SurfaceElevated else SurfaceDark)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) ClockDigitalGreen else BorderHairline,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectTable(table.tableCode) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = table.displayName + if (table.isHidden) " (Ẩn)" else "",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "B:${table.bCount} P:${table.pCount} T:${table.tCount}",
                            color = TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveTableStatsCard(
    table: TableSummary,
    records: List<RoundRecordEntity>,
    onRename: () -> Unit,
    onToggleHidden: () -> Unit,
    onClearHistory: () -> Unit,
    onDeleteTable: () -> Unit,
    onAddManualRound: (BpResult) -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss dd/MM", Locale.getDefault()) }
    val updatedText = if (table.lastUpdatedAt > 0L) timeFormatter.format(Date(table.lastUpdatedAt)) else "--"

    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Table Header & Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bàn ${table.displayName}",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Mã gốc: ${table.tableCode} · ${table.totalRounds} ván · Cập nhật: $updatedText",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Row {
                    IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Đổi tên bàn", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onToggleHidden, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (table.isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Ẩn/Hiện bàn",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDeleteTable, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa bàn", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                    }
                }
            }

            // B (Red), P (Green), T (Yellow) Stat Blocks
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatColorTile(
                    label = "B · CÁI",
                    subtitle = "Banker",
                    count = table.bCount,
                    percent = table.bPercent,
                    bgColor = ColorBankerRed,
                    fgColor = Color.White,
                    modifier = Modifier.weight(1f),
                    onQuickAdd = { onAddManualRound(BpResult.B) }
                )
                StatColorTile(
                    label = "P · CON",
                    subtitle = "Player",
                    count = table.pCount,
                    percent = table.pPercent,
                    bgColor = ColorPlayerGreen,
                    fgColor = Color.White,
                    modifier = Modifier.weight(1f),
                    onQuickAdd = { onAddManualRound(BpResult.P) }
                )
                StatColorTile(
                    label = "T · HÒA",
                    subtitle = "Tie",
                    count = table.tCount,
                    percent = table.tPercent,
                    bgColor = ColorTieYellow,
                    fgColor = ColorTieTextDark,
                    modifier = Modifier.weight(1f),
                    onQuickAdd = { onAddManualRound(BpResult.T) }
                )
            }

            // Prominent Cái / Con / Hòa Historical Status Callout
            val lastRecord = records.lastOrNull()
            val streak = remember(records) {
                if (lastRecord == null) 0
                else {
                    var count = 0
                    for (idx in records.indices.reversed()) {
                        if (records[idx].result == lastRecord.result) count++ else break
                    }
                    count
                }
            }
            val (domVi, domPct, domBg, domFg) = when {
                table.totalRounds == 0 -> listOf("Chưa có dữ liệu", 0f, ColorBankerRed, Color.White)
                table.pCount > table.bCount && table.pCount >= table.tCount ->
                    listOf("CON (P)", table.pPercent, ColorPlayerGreen, Color.White)
                table.tCount > table.bCount && table.tCount > table.pCount ->
                    listOf("HÒA (T)", table.tPercent, ColorTieYellow, ColorTieTextDark)
                else -> listOf("CÁI (B)", table.bPercent, ColorBankerRed, Color.White)
            }
            val lastVi = when (lastRecord?.result) {
                BpResult.B -> "CÁI (B)"
                BpResult.P -> "CON (P)"
                BpResult.T -> "HÒA (T)"
                null -> "Chưa có"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgSlate)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(domBg as Color),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            table.totalRounds == 0 -> "-"
                            table.pCount > table.bCount && table.pCount >= table.tCount -> "P"
                            table.tCount > table.bCount && table.tCount > table.pCount -> "T"
                            else -> "B"
                        },
                        color = domFg as Color,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (table.totalRounds == 0) {
                            "Chưa có dữ liệu bàn"
                        } else {
                            String.format(Locale.US, "Nghiêng lịch sử: %s (%.1f%%)", domVi as String, domPct as Float)
                        },
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ván gần nhất: $lastVi" + if (streak > 1) " · Chuỗi $streak ván" else "",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = "Tỷ lệ xuất hiện lịch sử thực tế (tính trên ${table.totalRounds} ván đã lưu, không phải xác suất dự đoán).",
                color = TextMuted,
                fontSize = 11.sp
            )

            // Historical Proportion Bar & Sequence Bead Chart
            HistoryDistributionChart(table = table, records = records)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClearHistory) {
                    Text("Xóa lịch sử bàn này", color = Color(0xFFF87171), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun StatColorTile(
    label: String,
    subtitle: String,
    count: Int,
    percent: Float,
    bgColor: Color,
    fgColor: Color,
    modifier: Modifier = Modifier,
    onQuickAdd: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable { onQuickAdd() }
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = count.toString(),
            color = fgColor,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = String.format(Locale.US, "%.1f%%", percent),
            color = fgColor.copy(alpha = 0.92f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "$subtitle (+1)",
            color = fgColor.copy(alpha = 0.78f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun HistoryDistributionChart(
    table: TableSummary,
    records: List<RoundRecordEntity>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgSlate)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Biểu đồ phân bố & chuỗi lịch sử (tối đa 36 ván gần nhất)",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )

        // Stacked Horizontal Distribution Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
        ) {
            val total = table.totalRounds.coerceAtLeast(1).toFloat()
            val bW = (table.bCount / total) * size.width
            val pW = (table.pCount / total) * size.width
            val tW = (table.tCount / total) * size.width

            if (table.totalRounds == 0) {
                drawRect(color = BorderHairline, size = size)
            } else {
                drawRect(color = ColorBankerRed, topLeft = Offset.Zero, size = Size(bW, size.height))
                drawRect(color = ColorPlayerGreen, topLeft = Offset(bW, 0f), size = Size(pW, size.height))
                drawRect(color = ColorTieYellow, topLeft = Offset(bW + pW, 0f), size = Size(tW, size.height))
            }
        }

        // Bead Sequence Strip
        val tail = records.takeLast(36)
        if (tail.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(tail, key = { it.id }) { item ->
                    val (bg, fg) = when (item.result) {
                        BpResult.B -> ColorBankerRed to Color.White
                        BpResult.P -> ColorPlayerGreen to Color.White
                        BpResult.T -> ColorTieYellow to ColorTieTextDark
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.result.code,
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTableStateCard(onStartCaptureClick: () -> Unit) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Chưa có bàn nào được ghi nhận",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(
                text = "Nhấn Bắt đầu để cấp quyền MediaProjection. Ứng dụng sẽ tự động phát hiện mọi mã bàn xuất hiện trên màn hình (ví dụ: C05, 08, 123, A102, TABLE09...) và tách riêng dữ liệu từng bàn.",
                color = TextMuted,
                fontSize = 13.sp
            )
            Button(
                onClick = onStartCaptureClick,
                colors = ButtonDefaults.buttonColors(containerColor = ColorPlayerGreen)
            ) {
                Text("Bắt đầu quét màn hình LIVE")
            }
        }
    }
}

@Composable
private fun DataManagementRow(
    activeTableCode: String?,
    onExportCsv: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onExportCsv,
            modifier = Modifier.weight(1f),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderHairline)
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (activeTableCode != null) "CSV ($activeTableCode)" else "Xuất CSV",
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        OutlinedButton(
            onClick = onBackupJson,
            modifier = Modifier.weight(1f),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderHairline)
        ) {
            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Sao lưu", fontSize = 12.sp, maxLines = 1)
        }
        OutlinedButton(
            onClick = onRestoreJson,
            modifier = Modifier.weight(1f),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderHairline)
        ) {
            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Khôi phục", fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun RoundHistoryRow(
    record: RoundRecordEntity,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val (bg, fg) = when (record.result) {
        BpResult.B -> ColorBankerRed to Color.White
        BpResult.P -> ColorPlayerGreen to Color.White
        BpResult.T -> ColorTieYellow to ColorTieTextDark
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEditClick() }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(record.result.code, color = fg, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Column {
                    Text(
                        text = "Ván #${record.sequenceIndex} · ${record.result.labelVi}" +
                            if (record.isEdited) " (Đã sửa)" else "",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${formatter.format(Date(record.capturedAt))} · ${record.rawOcrText}",
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row {
                IconButton(onClick = onEditClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Sửa OCR", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDeleteClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Xóa ván", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
        HorizontalDivider(color = BorderHairline.copy(alpha = 0.6f))
    }
}

@Composable
private fun EditOcrRecordDialog(
    record: RoundRecordEntity,
    onDismiss: () -> Unit,
    onSelectResult: (BpResult) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sửa kết quả OCR ván #${record.sequenceIndex}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Chọn kết quả chính xác cho bàn ${record.tableCode}:")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSelectResult(BpResult.B) },
                        colors = ButtonDefaults.buttonColors(containerColor = ColorBankerRed),
                        modifier = Modifier.weight(1f)
                    ) { Text("B", color = Color.White, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { onSelectResult(BpResult.P) },
                        colors = ButtonDefaults.buttonColors(containerColor = ColorPlayerGreen),
                        modifier = Modifier.weight(1f)
                    ) { Text("P", color = Color.White, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { onSelectResult(BpResult.T) },
                        colors = ButtonDefaults.buttonColors(containerColor = ColorTieYellow),
                        modifier = Modifier.weight(1f)
                    ) { Text("T", color = ColorTieTextDark, fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun RenameTableDialog(
    table: TableSummary,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(table.displayName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đổi tên bàn ${table.tableCode}") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên hiển thị") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(name) }) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun AddTableCodeDialog(
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm mã bàn tùy ý") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Ví dụ: C05, 08, A102, TABLE09") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onAdd(code) }) { Text("Thêm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
