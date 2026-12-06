package com.bptabletracker.app.ocr

import com.bptabletracker.app.data.model.BpResult
import com.bptabletracker.app.data.repository.TrackerRepository
import java.util.concurrent.ConcurrentHashMap

/**
 * Prevents duplicate round recordings across consecutive video frames, scrolling transitions,
 * and temporary table disappearance/reappearance.
 */
class DeduplicationEngine(
    private val repository: TrackerRepository
) {
    private data class PendingFrame(
        val signature: String,
        val confirmCount: Int
    )

    private val pendingByTable = ConcurrentHashMap<String, PendingFrame>()
    private val lastBannerCommitAt = ConcurrentHashMap<String, Pair<String, Long>>()

    suspend fun processObservations(observations: List<ParsedTableObservation>, nowMs: Long): Int {
        var committedRounds = 0

        for (obs in observations) {
            // Require 2 consecutive consistent OCR frames before committing to eliminate transient OCR noise
            val prevPending = pendingByTable[obs.tableCode]
            val confirmed = if (prevPending != null && prevPending.signature == obs.signature) {
                val nextCount = prevPending.confirmCount + 1
                pendingByTable[obs.tableCode] = prevPending.copy(confirmCount = nextCount)
                nextCount >= 2
            } else {
                pendingByTable[obs.tableCode] = PendingFrame(obs.signature, confirmCount = 1)
                false
            }

            if (!confirmed) continue

            val existingTable = repository.getTableByCode(obs.tableCode)

            // Mode 1: Counter-based lobby/table summary (e.g. "B 19 P 22 T 3")
            if (obs.observedB != null && obs.observedP != null) {
                val curB = obs.observedB
                val curP = obs.observedP
                val curT = obs.observedT ?: (existingTable?.lastObservedT ?: 0)

                if (existingTable == null) {
                    // Brand new table discovered dynamically!
                    val initialRounds = buildDeltaRounds(curB, curP, curT)
                    repository.appendDetectedRounds(
                        tableCode = obs.tableCode,
                        rounds = initialRounds,
                        rawOcrText = obs.rawSnippet,
                        observedB = curB,
                        observedP = curP,
                        observedT = curT,
                        signature = obs.signature,
                        capturedAt = nowMs
                    )
                    committedRounds += initialRounds.size
                } else {
                    val prevB = existingTable.lastObservedB
                    val prevP = existingTable.lastObservedP
                    val prevT = existingTable.lastObservedT

                    if (curB == prevB && curP == prevP && curT == prevT) {
                        // Identical counters -> ignore duplicate frame
                        continue
                    }

                    val isShoeReset = curB < prevB || curP < prevP || curT < prevT
                    val deltaB = if (isShoeReset) curB else (curB - prevB)
                    val deltaP = if (isShoeReset) curP else (curP - prevP)
                    val deltaT = if (isShoeReset) curT else (curT - prevT)

                    // Guard against unreasonable OCR spikes (>12 rounds in a single 1s interval unless brand new shoe)
                    val totalDelta = deltaB + deltaP + deltaT
                    if (!isShoeReset && totalDelta > 12) {
                        continue
                    }

                    val newRounds = buildDeltaRounds(deltaB, deltaP, deltaT)
                    if (newRounds.isNotEmpty()) {
                        repository.appendDetectedRounds(
                            tableCode = obs.tableCode,
                            rounds = newRounds,
                            rawOcrText = obs.rawSnippet,
                            observedB = curB,
                            observedP = curP,
                            observedT = curT,
                            signature = obs.signature,
                            capturedAt = nowMs
                        )
                        committedRounds += newRounds.size
                    }
                }
            } else if (obs.singleRoundResult != null) {
                // Mode 2: Single-round outcome banner ("BANKER WIN", "PLAYER WIN", "TIE")
                val lastBanner = lastBannerCommitAt[obs.tableCode]
                val isCooldownExpired = lastBanner == null ||
                    (nowMs - lastBanner.second) >= BANNER_COOLDOWN_MS ||
                    lastBanner.first != obs.signature

                if (isCooldownExpired && lastBanner?.first != obs.signature) {
                    val prevB = existingTable?.lastObservedB ?: 0
                    val prevP = existingTable?.lastObservedP ?: 0
                    val prevT = existingTable?.lastObservedT ?: 0
                    val nextB = prevB + if (obs.singleRoundResult == BpResult.B) 1 else 0
                    val nextP = prevP + if (obs.singleRoundResult == BpResult.P) 1 else 0
                    val nextT = prevT + if (obs.singleRoundResult == BpResult.T) 1 else 0

                    repository.appendDetectedRounds(
                        tableCode = obs.tableCode,
                        rounds = listOf(obs.singleRoundResult),
                        rawOcrText = obs.rawSnippet,
                        observedB = nextB,
                        observedP = nextP,
                        observedT = nextT,
                        signature = obs.signature,
                        capturedAt = nowMs
                    )
                    lastBannerCommitAt[obs.tableCode] = obs.signature to nowMs
                    committedRounds += 1
                }
            }
        }

        return committedRounds
    }

    private fun buildDeltaRounds(deltaB: Int, deltaP: Int, deltaT: Int): List<BpResult> {
        val list = mutableListOf<BpResult>()
        repeat(deltaB.coerceAtLeast(0)) { list.add(BpResult.B) }
        repeat(deltaP.coerceAtLeast(0)) { list.add(BpResult.P) }
        repeat(deltaT.coerceAtLeast(0)) { list.add(BpResult.T) }
        return list
    }

    fun resetSessionCache() {
        pendingByTable.clear()
        lastBannerCommitAt.clear()
    }

    companion object {
        private const val BANNER_COOLDOWN_MS = 5_000L
    }
}
