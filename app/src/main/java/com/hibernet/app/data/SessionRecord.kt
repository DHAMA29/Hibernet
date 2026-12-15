package com.hibernet.app.data

/** Satu baris riwayat sesi Ultra Mode. Disimpan lokal di filesDir (JSON). */
data class SessionRecord(
    val startedAt: Long,
    val endedAt: Long,
    val durationMs: Long,
    val startBattery: Int,
    val endBattery: Int,
    val maxClients: Int
)
