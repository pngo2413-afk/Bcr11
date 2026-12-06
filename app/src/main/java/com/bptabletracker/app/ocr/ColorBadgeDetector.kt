package com.bptabletracker.app.ocr

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.bptabletracker.app.data.model.BpResult

/**
 * Inspects HSV pixel colors immediately to the left of numeric OCR tokens
 * when game lobbies render B/P/T inside small colored circles that OCR may skip.
 */
object ColorBadgeDetector {

    fun detectColorBadgeLeftOf(bitmap: Bitmap, numberBox: Rect): BpResult? {
        if (bitmap.isRecycled) return null

        // Sample a small patch just to the left of the number bounding box
        val sampleWidth = (numberBox.height() * 1.1f).toInt().coerceIn(10, 48)
        val startX = (numberBox.left - sampleWidth - 4).coerceAtLeast(0)
        val endX = (numberBox.left - 2).coerceAtLeast(startX + 1).coerceAtMost(bitmap.width)
        val startY = (numberBox.top - 2).coerceAtLeast(0)
        val endY = (numberBox.bottom + 2).coerceAtMost(bitmap.height)

        if (endX <= startX || endY <= startY) return null

        var redHits = 0
        var blueOrGreenPlayerHits = 0
        var greenTieHits = 0
        var yellowTieHits = 0

        val hsv = FloatArray(3)
        val stepX = ((endX - startX) / 5).coerceAtLeast(1)
        val stepY = ((endY - startY) / 5).coerceAtLeast(1)

        var y = startY
        while (y < endY) {
            var x = startX
            while (x < endX) {
                val pixel = bitmap.getPixel(x, y)
                Color.colorToHSV(pixel, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                if (sat >= 0.40f && value >= 0.30f) {
                    when {
                        // Banker Red circle (hue 340..360 or 0..20)
                        hue <= 20f || hue >= 340f -> redHits++
                        // Yellow Tie badge (hue 38..68)
                        hue in 38f..68f -> yellowTieHits++
                        // Green circle (Tie in lobby / Player in tracker UI: hue 85..155)
                        hue in 85f..155f -> greenTieHits++
                        // Player Blue circle in standard lobbies (hue 190..250)
                        hue in 190f..250f -> blueOrGreenPlayerHits++
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val maxHits = maxOf(redHits, blueOrGreenPlayerHits, greenTieHits, yellowTieHits)
        if (maxHits < 3) return null

        return when (maxHits) {
            redHits -> BpResult.B
            blueOrGreenPlayerHits -> BpResult.P
            yellowTieHits -> BpResult.T
            greenTieHits -> BpResult.T
            else -> null
        }
    }
}
