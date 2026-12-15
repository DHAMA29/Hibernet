package com.hibernet.app.engine

/**
 * Status mesin Ultra Mode HIBERNET.
 *
 * Aturan penting:
 * - ACTIVE hanya ditampilkan bila koneksi hotspot berhasil dikonfirmasi
 *   (perangkat terdeteksi / terdeteksi oleh sistem / konfirmasi pengguna).
 * - Jika mobile data turun, status menjadi DISCONNECTED.
 * - Jika hotspot belum terkonfirmasi, status menjadi PARTIALLY ACTIVE.
 */
enum class UltraModeStatus(val label: String) {
    READY("READY"),
    ACTIVATING("ACTIVATING"),
    ACTIVE("ACTIVE"),
    PARTIALLY_ACTIVE("PARTIALLY ACTIVE"),
    DISCONNECTED("DISCONNECTED"),
    ERROR("ERROR")
}
