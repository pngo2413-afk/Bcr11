package com.bptabletracker.app.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.bptabletracker.app.data.model.BpResult

data class OcrTextLine(
    val text: String,
    val boundingBox: Rect
)

data class ParsedTableObservation(
    val tableCode: String,
    val observedB: Int?,
    val observedP: Int?,
    val observedT: Int?,
    val singleRoundResult: BpResult?,
    val rawSnippet: String,
    val signature: String
)

/**
 * Dynamically extracts unlimited table codes and B/P/T statistics or single-round outcomes
 * from spatially clustered OCR lines without any hardcoded table whitelist.
 */
object DynamicTableParser {

    // Explicit keyword + table identifier (e.g., "Baccarat C05", "Table 08", "Bàn 123", "VIP-888", "TABLE09")
    private val KEYWORD_TABLE_REGEX = Regex(
        pattern = """(?i)\b(?:baccarat|bàn|ban|table|tbl|room|phòng|phong|vip|speed|bacc|no\.?|#)\s*[:\-]?\s*([A-Z0-9]{1,5}[-_]?[0-9]{1,5}|[A-Z]{1,4}[0-9]{1,5}|[0-9]{2,5})\b"""
    )

    // Standalone alphanumeric code (e.g., "C05", "A102", "T88", "VIP09", "S12")
    private val ALPHANUMERIC_CODE_REGEX = Regex(
        pattern = """\b([A-Z]{1,5}[-_]?[0-9]{1,5})\b"""
    )

    // Pure numeric table code (e.g., "05", "08", "123", "888") when anchored near B/P/T labels
    private val PURE_NUMERIC_CODE_REGEX = Regex(
        pattern = """(?<![:.,$%\d])\b([0-9]{2,4})\b(?![:.,$%\d])"""
    )

    // Counter triple or pairs: "B 19 P 22 T 3", "B:19 P:22 T:3", "Banker 19 Player 22 Tie 3"
    private val B_COUNT_REGEX = Regex("""(?i)(?:\bB\b|\bBANKER\b|\bCÁI\b|\bCAI\b)\s*[:\-]?\s*(\d{1,3})\b""")
    private val P_COUNT_REGEX = Regex("""(?i)(?:\bP\b|\bPLAYER\b|\bCON\b)\s*[:\-]?\s*(\d{1,3})\b""")
    private val T_COUNT_REGEX = Regex("""(?i)(?:\bT\b|\bTIE\b|\bHÒA\b|\bHOA\b)\s*[:\-]?\s*(\d{1,3})\b""")

    // Compact adjacent counters sometimes read by ML Kit as "B19 P22 T3"
    private val COMPACT_B_REGEX = Regex("""(?i)\bB(\d{1,3})\b""")
    private val COMPACT_P_REGEX = Regex("""(?i)\bP(\d{1,3})\b""")
    private val COMPACT_T_REGEX = Regex("""(?i)\bT(\d{1,3})\b""")

    // Single round win banners
    private val BANNER_B_REGEX = Regex("""(?i)\b(?:BANKER\s+WIN|B\s+WIN|CÁI\s+THẮNG|CAI\s+THANG|BANKER\s+NATURAL)\b""")
    private val BANNER_P_REGEX = Regex("""(?i)\b(?:PLAYER\s+WIN|P\s+WIN|CON\s+THẮNG|CON\s+THANG|PLAYER\s+NATURAL)\b""")
    private val BANNER_T_REGEX = Regex("""(?i)\b(?:TIE\s+GAME|TIE\s+WIN|T\s+WIN|\bHÒA\b|\bHOA\b)\b""")

    private val IGNORED_ALPHANUMERIC_TOKENS = setOf(
        "KB", "MB", "GB", "AM", "PM", "FPS", "HD", "4K", "3G", "4G", "5G", "VIP"
    )

    private data class Anchor(
        val tableCode: String,
        val rect: Rect
    )

    fun parse(
        lines: List<OcrTextLine>,
        screenHeightPx: Int,
        frameBitmap: Bitmap? = null
    ): List<ParsedTableObservation> {
        if (lines.isEmpty()) return emptyList()

        val sortedLines = lines.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
        val anchors = detectTableAnchors(sortedLines)

        if (anchors.isEmpty()) {
            // Fallback: check if the full screen is a single active table without header label
            val joined = sortedLines.joinToString(" ") { it.text }
            val fallbackCode = extractAnyCodeFromText(joined) ?: return emptyList()
            val obs = buildObservation(fallbackCode, sortedLines, frameBitmap)
            return if (obs != null) listOf(obs) else emptyList()
        }

        val maxRegionHeight = (screenHeightPx * 0.34f).toInt().coerceAtLeast(280)
        val observations = mutableListOf<ParsedTableObservation>()
        val seenCodes = mutableSetOf<String>()

        for (i in anchors.indices) {
            val anchor = anchors[i]
            if (!seenCodes.add(anchor.tableCode)) continue

            val regionTop = (anchor.rect.top - 24).coerceAtLeast(0)
            val nextSameColumnTop = anchors
                .drop(i + 1)
                .firstOrNull { other ->
                    other.rect.top > anchor.rect.top + 40 &&
                        horizontalOverlapOrSameColumn(anchor.rect, other.rect)
                }?.rect?.top

            val regionBottom = minOf(
                nextSameColumnTop?.minus(8) ?: Int.MAX_VALUE,
                anchor.rect.top + maxRegionHeight
            )

            val regionLines = sortedLines.filter { line ->
                val centerY = line.boundingBox.centerY()
                centerY in regionTop..regionBottom
            }

            buildObservation(anchor.tableCode, regionLines, frameBitmap)?.let { observations.add(it) }
        }

        return observations
    }

    private fun detectTableAnchors(sortedLines: List<OcrTextLine>): List<Anchor> {
        val anchors = mutableListOf<Anchor>()

        for (i in sortedLines.indices) {
            val line = sortedLines[i]
            val text = line.text.trim()
            if (text.isEmpty()) continue

            val keywordMatch = KEYWORD_TABLE_REGEX.find(text)
            if (keywordMatch != null) {
                val code = normalizeCode(keywordMatch.groupValues[1])
                if (isValidTableCode(code)) {
                    anchors.add(Anchor(code, line.boundingBox))
                    continue
                }
            }

            val alphaMatch = ALPHANUMERIC_CODE_REGEX.find(text)
            if (alphaMatch != null) {
                val candidate = normalizeCode(alphaMatch.groupValues[1])
                if (isValidTableCode(candidate) && !isIgnoredToken(candidate)) {
                    anchors.add(Anchor(candidate, line.boundingBox))
                    continue
                }
            }

            // Pure numeric codes (e.g., "05", "08", "123", "888") only count as table headers
            // if a B/P/T indicator appears in the same or nearby lines below.
            val numMatch = PURE_NUMERIC_CODE_REGEX.find(text)
            if (numMatch != null && text.length <= 16) {
                val candidate = normalizeCode(numMatch.groupValues[1])
                val hasNearbyBpIndicator = sortedLines.any { other ->
                    other.boundingBox.top >= line.boundingBox.top &&
                        other.boundingBox.top <= line.boundingBox.top + 360 &&
                        (B_COUNT_REGEX.containsMatchIn(other.text) || P_COUNT_REGEX.containsMatchIn(other.text))
                }
                if (hasNearbyBpIndicator && isValidTableCode(candidate)) {
                    anchors.add(Anchor(candidate, line.boundingBox))
                }
            }
        }

        return anchors
    }

    private fun buildObservation(
        tableCode: String,
        regionLines: List<OcrTextLine>,
        frameBitmap: Bitmap?
    ): ParsedTableObservation? {
        val combinedText = regionLines.joinToString(" | ") { it.text.trim() }

        var bVal = extractCount(combinedText, B_COUNT_REGEX, COMPACT_B_REGEX)
        var pVal = extractCount(combinedText, P_COUNT_REGEX, COMPACT_P_REGEX)
        var tVal = extractCount(combinedText, T_COUNT_REGEX, COMPACT_T_REGEX)

        // Hybrid fallback: if OCR missed tiny letters inside colored B/P/T circles,
        // inspect HSV pixel colors directly to the left of small numeric tokens.
        if (frameBitmap != null && (bVal == null || pVal == null)) {
            for (line in regionLines) {
                val trimmed = line.text.trim()
                val num = trimmed.toIntOrNull()
                if (num != null && num in 0..200) {
                    when (ColorBadgeDetector.detectColorBadgeLeftOf(frameBitmap, line.boundingBox)) {
                        BpResult.B -> if (bVal == null) bVal = num
                        BpResult.P -> if (pVal == null) pVal = num
                        BpResult.T -> if (tVal == null) tVal = num
                        null -> {}
                    }
                }
            }
        }

        val singleRound = when {
            BANNER_B_REGEX.containsMatchIn(combinedText) -> BpResult.B
            BANNER_P_REGEX.containsMatchIn(combinedText) -> BpResult.P
            BANNER_T_REGEX.containsMatchIn(combinedText) -> BpResult.T
            else -> null
        }

        // Only emit if we found either B/P counters or a round-win banner
        if (bVal == null && pVal == null && tVal == null && singleRound == null) {
            return null
        }

        val safeB = bVal ?: 0
        val safeP = pVal ?: 0
        val safeT = tVal ?: 0

        val sig = "$tableCode|B=$safeB|P=$safeP|T=$safeT|R=${singleRound?.code ?: "-"}"
        return ParsedTableObservation(
            tableCode = tableCode,
            observedB = bVal,
            observedP = pVal,
            observedT = tVal,
            singleRoundResult = singleRound,
            rawSnippet = combinedText.take(240),
            signature = sig
        )
    }

    private fun extractCount(text: String, primary: Regex, compact: Regex): Int? {
        val m1 = primary.find(text)
        if (m1 != null) {
            return m1.groupValues[1].toIntOrNull()?.takeIf { it in 0..300 }
        }
        val m2 = compact.find(text)
        if (m2 != null) {
            return m2.groupValues[1].toIntOrNull()?.takeIf { it in 0..300 }
        }
        return null
    }

    private fun extractAnyCodeFromText(text: String): String? {
        KEYWORD_TABLE_REGEX.find(text)?.let {
            val c = normalizeCode(it.groupValues[1])
            if (isValidTableCode(c)) return c
        }
        ALPHANUMERIC_CODE_REGEX.find(text)?.let {
            val c = normalizeCode(it.groupValues[1])
            if (isValidTableCode(c) && !isIgnoredToken(c)) return c
        }
        return null
    }

    private fun horizontalOverlapOrSameColumn(a: Rect, b: Rect): Boolean {
        val overlap = minOf(a.right, b.right) - maxOf(a.left, b.left)
        return overlap > 0 || kotlin.math.abs(a.centerX() - b.centerX()) < 260
    }

    private fun normalizeCode(raw: String): String =
        raw.trim().uppercase().replace("_", "-")

    private fun isIgnoredToken(code: String): Boolean =
        IGNORED_ALPHANUMERIC_TOKENS.any { code.endsWith(it) || code == it }

    private fun isValidTableCode(code: String): Boolean {
        if (code.length < 2 || code.length > 16) return false
        if (code.contains(":")) return false
        return code.any { it.isDigit() }
    }
}
