package com.bptabletracker.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.bptabletracker.app.data.model.CaptureStatus
import com.bptabletracker.app.overlay.FloatingOverlayService
import com.bptabletracker.app.service.CaptureStateBus
import com.bptabletracker.app.service.ScreenCaptureService
import com.bptabletracker.app.ui.screens.MainScreen
import com.bptabletracker.app.ui.theme.BPTableTrackerTheme
import com.bptabletracker.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingCsvTableFilter: String? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchScreenCapturePrompt()
        } else {
            CaptureStateBus.reportError("Cần quyền thông báo (Android 13+) để chạy dịch vụ nhận diện nền.")
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, intent)
        } else {
            CaptureStateBus.reportError("Người dùng đã từ chối quyền chia sẻ màn hình.")
        }
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            startOverlayService()
        } else {
            CaptureStateBus.reportError("Chưa được cấp quyền hiển thị trên ứng dụng khác (Overlay).")
        }
    }

    private val exportCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportCsvToUri(it, pendingCsvTableFilter) }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportBackupToUri(it) }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.restoreBackupFromUri(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BPTableTrackerTheme {
                MainScreen(
                    viewModel = viewModel,
                    onStartCaptureClick = { requestStartCapture() },
                    onPauseResumeClick = { togglePauseResume() },
                    onStopCaptureClick = { stopCaptureService() },
                    onToggleOverlayClick = { toggleOverlay() },
                    onExportCsvClick = { tableFilter ->
                        pendingCsvTableFilter = tableFilter
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        val suffix = tableFilter ?: "ALL"
                        exportCsvLauncher.launch("BPTracker_${suffix}_$stamp.csv")
                    },
                    onBackupJsonClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportBackupLauncher.launch("BPTracker_Backup_$stamp.json")
                    },
                    onRestoreJsonClick = {
                        restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                    }
                )
            }
        }
    }

    private fun requestStartCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        launchScreenCapturePrompt()
    }

    private fun launchScreenCapturePrompt() {
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun togglePauseResume() {
        val action = if (CaptureStateBus.captureStatus.value == CaptureStatus.LIVE) {
            ScreenCaptureService.ACTION_PAUSE
        } else {
            ScreenCaptureService.ACTION_RESUME
        }
        startService(Intent(this, ScreenCaptureService::class.java).apply { this.action = action })
    }

    private fun stopCaptureService() {
        startService(
            Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_STOP
            }
        )
    }

    private fun toggleOverlay() {
        if (CaptureStateBus.overlayVisible.value) {
            startService(
                Intent(this, FloatingOverlayService::class.java).apply {
                    action = FloatingOverlayService.ACTION_CLOSE
                }
            )
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayPermissionLauncher.launch(intent)
        } else {
            startOverlayService()
        }
    }

    private fun startOverlayService() {
        val intent = Intent(this, FloatingOverlayService::class.java).apply {
            action = FloatingOverlayService.ACTION_SHOW
        }
        ContextCompat.startForegroundService(this, intent)
    }
}
