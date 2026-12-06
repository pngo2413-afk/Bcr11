package com.bptabletracker.app.overlay

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bptabletracker.app.BpTrackerApp
import com.bptabletracker.app.MainActivity
import com.bptabletracker.app.R
import com.bptabletracker.app.data.model.CaptureStatus
import com.bptabletracker.app.data.model.TableSummary
import com.bptabletracker.app.service.CaptureStateBus
import com.bptabletracker.app.service.ScreenCaptureService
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private class OverlayViewOwner : SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}

class FloatingOverlayService : LifecycleService() {

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var viewOwner: OverlayViewOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val clockFlow = flow {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) {
            emit(formatter.format(Date()))
            delay(1000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_SHOW, null -> {
                if (!Settings.canDrawOverlays(this)) {
                    CaptureStateBus.setOverlayVisible(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                showOverlayIfNeeded()
            }
            ACTION_CLOSE -> {
                closeOverlayService()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showOverlayIfNeeded() {
        if (composeView != null) {
            CaptureStateBus.setOverlayVisible(true)
            return
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 180
        }
        layoutParams = params

        val owner = OverlayViewOwner().also { it.onCreate() }
        viewOwner = owner

        val app = application as BpTrackerApp
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val tables by app.repository.observeAllTableSummaries().collectAsState(initial = emptyList())
                val selectedCode by CaptureStateBus.selectedTableCode.collectAsState()
                val captureStatus by CaptureStateBus.captureStatus.collectAsState()
                val clockText by clockFlow.collectAsState(initial = "--:--:--")

                val activeTable: TableSummary? = remember(tables, selectedCode) {
                    tables.firstOrNull { it.tableCode == selectedCode }
                        ?: tables.firstOrNull { !it.isHidden }
                }

                FloatingOverlayContent(
                    table = activeTable,
                    status = captureStatus,
                    clockText = clockText,
                    onDrag = { dx, dy ->
                        layoutParams?.let { lp ->
                            lp.x += dx.roundToInt()
                            lp.y += dy.roundToInt()
                            windowManager?.updateViewLayout(this, lp)
                        }
                    },
                    onTogglePause = {
                        val action = if (captureStatus == CaptureStatus.LIVE) {
                            ScreenCaptureService.ACTION_PAUSE
                        } else {
                            ScreenCaptureService.ACTION_RESUME
                        }
                        val svcIntent = Intent(this@FloatingOverlayService, ScreenCaptureService::class.java).apply {
                            this.action = action
                        }
                        startService(svcIntent)
                    },
                    onClose = { closeOverlayService() }
                )
            }
        }

        composeView = view
        windowManager?.addView(view, params)
        CaptureStateBus.setOverlayVisible(true)
    }

    private fun closeOverlayService() {
        removeOverlayView()
        CaptureStateBus.setOverlayVisible(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun removeOverlayView() {
        composeView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {}
        }
        composeView = null
        viewOwner?.onDestroy()
        viewOwner = null
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingOpen = PendingIntent.getActivity(
            this, 10, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeIntent = Intent(this, FloatingOverlayService::class.java).apply {
            action = ACTION_CLOSE
        }
        val pendingClose = PendingIntent.getService(
            this, 11, closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, BpTrackerApp.CHANNEL_OVERLAY_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Cửa sổ nổi Overlay đang hiển thị")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Đóng", pendingClose)
            .build()
    }

    override fun onDestroy() {
        removeOverlayView()
        CaptureStateBus.setOverlayVisible(false)
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 1002
        const val ACTION_SHOW = "com.bptabletracker.app.ACTION_SHOW_OVERLAY"
        const val ACTION_CLOSE = "com.bptabletracker.app.ACTION_CLOSE_OVERLAY"
    }
}

@Composable
private fun FloatingOverlayContent(
    table: TableSummary?,
    status: CaptureStatus,
    clockText: String,
    onDrag: (Float, Float) -> Unit,
    onTogglePause: () -> Unit,
    onClose: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var hiddenMode by remember { mutableStateOf(false) }

    if (hiddenMode) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(SurfaceDark.copy(alpha = 0.88f))
                .border(1.dp, BorderHairline, RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .clickable { hiddenMode = false }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (status) {
                            CaptureStatus.LIVE -> StatusLiveGreen
                            CaptureStatus.PAUSED -> StatusPausedAmber
                            CaptureStatus.STOPPED -> StatusStoppedSlate
                        }
                    )
            )
            Text(
                text = table?.displayName ?: "B/P",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    // Determine dominant historical side strictly from persisted Room counts (not prediction)
    val bCount = table?.bCount ?: 0
    val pCount = table?.pCount ?: 0
    val tCount = table?.tCount ?: 0
    val dominantLabel: String
    val dominantBg: Color
    val dominantFg: Color
    val dominantPct: Float

    when {
        table == null || table.totalRounds == 0 -> {
            dominantLabel = "B"
            dominantBg = ColorBankerRed
            dominantFg = Color.White
            dominantPct = 0f
        }
        pCount > bCount && pCount >= tCount -> {
            dominantLabel = "P"
            dominantBg = ColorPlayerGreen
            dominantFg = Color.White
            dominantPct = table.pPercent
        }
        tCount > bCount && tCount > pCount -> {
            dominantLabel = "T"
            dominantBg = ColorTieYellow
            dominantFg = ColorTieTextDark
            dominantPct = table.tPercent
        }
        else -> {
            dominantLabel = "B"
            dominantBg = ColorBankerRed
            dominantFg = Color.White
            dominantPct = table.bPercent
        }
    }

    val scanColor = when (status) {
        CaptureStatus.LIVE -> ClockDigitalGreen
        CaptureStatus.PAUSED -> StatusPausedAmber
        CaptureStatus.STOPPED -> StatusStoppedSlate
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceDark.copy(alpha = 0.88f))
            .border(1.dp, BorderHairline, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top scan indicator bar + window controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${table?.displayName ?: "---"} · ${status.label}",
                color = Color(0xFFCBD5E1),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(22.dp)) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Mở rộng / Thu gọn",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = { hiddenMode = true }, modifier = Modifier.size(22.dp)) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = "Ẩn tạm",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(14.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(22.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Đóng Overlay",
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Segmented scan progress line matching reference screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            repeat(12) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(scanColor.copy(alpha = if (status == CaptureStatus.LIVE) 0.9f else 0.4f))
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Dual circular badges: Left = dominant B/P/T, Right = exact historical %
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(dominantBg.copy(alpha = 0.85f))
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = dominantLabel,
                        color = dominantFg,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = when (dominantLabel) {
                            "B" -> "CÁI"
                            "P" -> "CON"
                            else -> "HÒA"
                        },
                        color = dominantFg.copy(alpha = 0.9f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(ColorPlayerGreen.copy(alpha = 0.82f))
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = String.format(Locale.US, "%.0f%%", dominantPct),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "L.Sử",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Digital segmented-style real-time clock below circles
        Text(
            text = clockText,
            color = ClockDigitalGreen,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            letterSpacing = 1.5.sp
        )

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B111E))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OverlayBadge(label = "B", value = bCount.toString(), bg = ColorBankerRed, fg = Color.White)
                    OverlayBadge(label = "P", value = pCount.toString(), bg = ColorPlayerGreen, fg = Color.White)
                    OverlayBadge(label = "T", value = tCount.toString(), bg = ColorTieYellow, fg = ColorTieTextDark)
                }
                Text(
                    text = String.format(
                        Locale.US,
                        "B %.1f%% · P %.1f%% · T %.1f%% (%d ván)",
                        table?.bPercent ?: 0f,
                        table?.pPercent ?: 0f,
                        table?.tPercent ?: 0f,
                        table?.totalRounds ?: 0
                    ),
                    color = Color(0xFFCBD5E1),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                if (status != CaptureStatus.STOPPED) {
                    Text(
                        text = if (status == CaptureStatus.LIVE) "Nhấn để Tạm dừng OCR" else "Nhấn để Tiếp tục OCR",
                        color = if (status == CaptureStatus.LIVE) StatusPausedAmber else StatusLiveGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onTogglePause() }
                            .padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayBadge(
    label: String,
    value: String,
    bg: Color,
    fg: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}
