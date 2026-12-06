package com.bptabletracker.app.data.model

enum class BpResult(val code: String, val labelVi: String) {
    B("B", "Banker (B)"),
    P("P", "Player (P)"),
    T("T", "Tie (T)");

    companion object {
        fun fromCode(raw: String): BpResult? {
            return when (raw.trim().uppercase()) {
                "B", "BANKER", "CAI", "CÁI" -> B
                "P", "PLAYER", "CON" -> P
                "T", "TIE", "HOA", "HÒA" -> T
                else -> null
            }
        }
    }
}
