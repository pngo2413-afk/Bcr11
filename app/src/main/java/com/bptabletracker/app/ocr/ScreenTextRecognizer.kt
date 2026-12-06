package com.bptabletracker.app.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Local on-device ML Kit OCR wrapper.
 * Images are processed strictly in memory and never transmitted to any external server.
 */
class ScreenTextRecognizer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeLines(bitmap: Bitmap): List<OcrTextLine> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val lines = mutableListOf<OcrTextLine>()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val box = line.boundingBox ?: block.boundingBox ?: Rect()
                            val clean = line.text.trim()
                            if (clean.isNotEmpty()) {
                                lines.add(OcrTextLine(text = clean, boundingBox = box))
                            }
                        }
                    }
                    if (continuation.isActive) {
                        continuation.resume(lines)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }
    }

    fun close() {
        recognizer.close()
    }
}
