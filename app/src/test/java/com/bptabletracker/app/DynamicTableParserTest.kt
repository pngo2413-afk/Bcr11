package com.bptabletracker.app

import android.graphics.Rect
import com.bptabletracker.app.data.model.BpResult
import com.bptabletracker.app.ocr.DynamicTableParser
import com.bptabletracker.app.ocr.OcrTextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicTableParserTest {

    @Test
    fun `parses multiple simultaneous lobby tables without mixing data`() {
        val lines = listOf(
            OcrTextLine("Baccarat C05", Rect(100, 120, 400, 150)),
            OcrTextLine("B 19 P 22 T 3", Rect(200, 310, 600, 340)),
            OcrTextLine("Baccarat C06", Rect(100, 420, 400, 450)),
            OcrTextLine("B 20 P 26 T 4", Rect(200, 610, 600, 640)),
            OcrTextLine("Baccarat A102", Rect(100, 720, 420, 750)),
            OcrTextLine("B 5 P 9 T 1", Rect(200, 910, 600, 940))
        )

        val result = DynamicTableParser.parse(lines, screenHeightPx = 1920)
        assertEquals(3, result.size)

        assertEquals("C05", result[0].tableCode)
        assertEquals(19, result[0].observedB)
        assertEquals(22, result[0].observedP)
        assertEquals(3, result[0].observedT)

        assertEquals("C06", result[1].tableCode)
        assertEquals(20, result[1].observedB)
        assertEquals(26, result[1].observedP)
        assertEquals(4, result[1].observedT)

        assertEquals("A102", result[2].tableCode)
        assertEquals(5, result[2].observedB)
        assertEquals(9, result[2].observedP)
        assertEquals(1, result[2].observedT)
    }

    @Test
    fun `parses arbitrary numeric and custom table codes`() {
        val lines = listOf(
            OcrTextLine("TABLE09", Rect(80, 100, 300, 140)),
            OcrTextLine("BANKER WIN", Rect(120, 220, 400, 260)),
            OcrTextLine("888", Rect(80, 500, 200, 540)),
            OcrTextLine("B:12 P:8 T:2", Rect(120, 640, 420, 680))
        )

        val result = DynamicTableParser.parse(lines, screenHeightPx = 1920)
        assertTrue(result.any { it.tableCode == "TABLE09" && it.singleRoundResult == BpResult.B })
        assertTrue(result.any { it.tableCode == "888" && it.observedB == 12 && it.observedP == 8 && it.observedT == 2 })
    }
}
