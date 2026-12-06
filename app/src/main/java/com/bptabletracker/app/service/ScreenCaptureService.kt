package com.bptabletracker.app.service

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.bptabletracker.app.BpTrackerApp
import com.bptabletracker.app.MainActivity
import com.bptabletracker.app.R
import com.bptabletracker.app.data.model.CaptureStatus
import com.bptabletracker.app.ocr.DeduplicationEngine
import com.bptabletracker.app.ocr.DynamicTableParser
import com.bptabletracker.app.ocr.ScreenTextRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ScreenCaptureService : LifecycleService() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null

    private lateinit var textRecognizer: ScreenTextRecognizer
    private lateinit var deduplicationEngine: DeduplicationEngine

    private val isProcessingFrame = AtomicBoolean(false)
    private val lastFrameProcessedAt = AtomicLong(0L)
    private var screenWidth = 1080
    private var screenHeight = 1920
    private var screenDensity = 320

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // Triggered when user revokes screen sharing from system UI or projection disconnects
            CaptureStateBus.reportError("Mất quyền chia sẻ màn hình hoặc hệ thống đã ngắt kết nối.")
            stopCaptureSession()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as BpTrackerApp
        textRecognizer = ScreenTextRecognizer()
        deduplicationEngine = DeduplicationEngine(app.repository)

        handlerThread = HandlerThread("BpScreenCaptureThread").apply { start() }
        backgroundHandler = Handler(handlerThread!!.looper)

        resolveDisplayMetrics()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    CaptureStateBus.reportError("Người dùng chưa cấp quyền chia sẻ màn hình.")
                    CaptureStateBus.setCaptureStatus(CaptureStatus.STOPPED)
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundCompat("Đang theo dõi màn hình (LIVE)")
                startProjection(resultCode, resultData)
            }
            ACTION_PAUSE -> {
                if (CaptureStateBus.captureStatus.value == CaptureStatus.LIVE) {
                    CaptureStateBus.setCaptureStatus(CaptureStatus.PAUSED)
                    updateNotification("Đã tạm dừng nhận diện (PAUSED)")
                }
            }
            ACTION_RESUME -> {
                if (mediaProjection != null && CaptureStateBus.captureStatus.value == CaptureStatus.PAUSED) {
                    CaptureStateBus.setCaptureStatus(CaptureStatus.LIVE)
                    updateNotification("Đang theo dõi màn hình (LIVE)")
                }
            }
            ACTION_STOP -> {
                stopCaptureSession()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        try {
            releaseProjectionResources()
            deduplicationEngine.resetSessionCache()

            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                CaptureStateBus.reportError("Không thể khởi tạo MediaProjection.")
                stopCaptureSession()
                return
            }

            // Mandatory on Android 14/15 before createVirtualDisplay
            projection.registerCallback(projectionCallback, backgroundHandler)
            mediaProjection = projection

            // Scale down resolution ~50% to optimize OCR speed and battery while keeping digits crisp
            val targetWidth = (screenWidth / 2).coerceAtLeast(540)
            val targetHeight = (screenHeight / 2).coerceAtLeast(960)

            val reader = ImageReader.newInstance(
                targetWidth,
                targetHeight,
                PixelFormat.RGBA_8888,
                2
            )
            imageReader = reader

            reader.setOnImageAvailableListener({ imgReader ->
                handleImageAvailable(imgReader, targetHeight)
            }, backgroundHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "BPTableTrackerVirtualDisplay",
                targetWidth,
                targetHeight,
                screenDensity / 2,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                backgroundHandler
            )

            CaptureStateBus.reportError(null)
            CaptureStateBus.setCaptureStatus(CaptureStatus.LIVE)
        } catch (se: SecurityException) {
            CaptureStateBus.reportError("Quyền MediaProjection bị từ chối hoặc hết hạn: ${se.message}")
            stopCaptureSession()
        } catch (e: Exception) {
            CaptureStateBus.reportError("Lỗi khởi tạo chia sẻ màn hình: ${e.message}")
            stopCaptureSession()
        }
    }

    private fun handleImageAvailable(reader: ImageReader, frameHeight: Int) {
        val latestImage: Image = try {
            reader.acquireLatestImage() ?: return
        } catch (_: Exception) {
            return
        }

        val now = System.currentTimeMillis()
        if (CaptureStateBus.captureStatus.value != CaptureStatus.LIVE ||
            now - lastFrameProcessedAt.get() < FRAME_INTERVAL_MS ||
            !isProcessingFrame.compareAndSet(false, true)
        ) {
            latestImage.close()
            return
        }

        lastFrameProcessedAt.set(now)
        val bitmap = convertImageToBitmap(latestImage)
        latestImage.close()

        if (bitmap == null) {
            isProcessingFrame.set(false)
            return
        }

        lifecycleScope.launch(Dispatchers.Default) {
            try {
                val lines = textRecognizer.recognizeLines(bitmap)
                val observations = DynamicTableParser.parse(lines, frameHeight, bitmap)
                if (observations.isNotEmpty()) {
                    deduplicationEngine.processObservations(observations, System.currentTimeMillis())
                    if (CaptureStateBus.selectedTableCode.value == null) {
                        CaptureStateBus.selectTable(observations.first().tableCode)
                    }
                }
                CaptureStateBus.markScanCompleted(System.currentTimeMillis())
            } catch (e: Exception) {
                CaptureStateBus.reportError("Lỗi OCR: ${e.message}")
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
                isProcessingFrame.set(false)
            }
        }
    }

    private fun convertImageToBitmap(image: Image): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val paddedWidth = image.width + rowPadding / pixelStride
            val rawBitmap = Bitmap.createBitmap(
                paddedWidth,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)

            if (rowPadding == 0) {
                rawBitmap
            } else {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                rawBitmap.recycle()
                cropped
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveDisplayMetrics() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
            screenDensity = resources.configuration.densityDpi
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
            screenDensity = metrics.densityDpi
        }
    }

    private fun stopCaptureSession() {
        CaptureStateBus.setCaptureStatus(CaptureStatus.STOPPED)
        releaseProjectionResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseProjectionResources() {
        try {
            virtualDisplay?.release()
            virtualDisplay = null
        } catch (_: Exception) {}

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
            imageReader = null
        } catch (_: Exception) {}

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
            mediaProjection = null
        } catch (_: Exception) {}
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, BpTrackerApp.CHANNEL_CAPTURE_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_media_pause, "Dừng", pendingStop)
            .build()
    }

    override fun onDestroy() {
        releaseProjectionResources()
        textRecognizer.close()
        handlerThread?.quitSafely()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        private const val FRAME_INTERVAL_MS = 850L

        const val ACTION_START = "com.bptabletracker.app.ACTION_START_CAPTURE"
        const val ACTION_PAUSE = "com.bptabletracker.app.ACTION_PAUSE_CAPTURE"
        const val ACTION_RESUME = "com.bptabletracker.app.ACTION_RESUME_CAPTURE"
        const val ACTION_STOP = "com.bptabletracker.app.ACTION_STOP_CAPTURE"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }
}
