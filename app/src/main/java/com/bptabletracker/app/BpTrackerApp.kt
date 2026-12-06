package com.bptabletracker.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.bptabletracker.app.data.local.AppDatabase
import com.bptabletracker.app.data.repository.TrackerRepository

class BpTrackerApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: TrackerRepository by lazy { TrackerRepository(database) }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val captureChannel = NotificationChannel(
                CHANNEL_CAPTURE_ID,
                getString(R.string.channel_capture_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_capture_desc)
            }

            val overlayChannel = NotificationChannel(
                CHANNEL_OVERLAY_ID,
                getString(R.string.channel_overlay_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.channel_overlay_desc)
            }

            manager.createNotificationChannel(captureChannel)
            manager.createNotificationChannel(overlayChannel)
        }
    }

    companion object {
        const val CHANNEL_CAPTURE_ID = "bp_tracker_capture_channel"
        const val CHANNEL_OVERLAY_ID = "bp_tracker_overlay_channel"
    }
}
