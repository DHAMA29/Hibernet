package com.hibernet.app.engine

/** Aksi yang bisa ditawarkan UI untuk menyelesaikan langkah yang butuh tindakan pengguna. */
enum class StepAction {
    NONE,
    OPEN_HOTSPOT_SETTINGS,
    OPEN_DATA_SETTINGS,
    OPEN_BATTERY_SAVER_PANEL,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_APP_NOTIFICATION_SETTINGS,
    REQUEST_BATTERY_OPTIMIZATION,
    OPEN_WRITE_SETTINGS
}

/**
 * Hasil satu langkah dari Ultra Mode Activation Engine.
 *
 * @param ok              apakah langkah terpenuhi
 * @param blocking        apakah hasil ini memengaruhi status final (ACTIVE / PARTIALLY ACTIVE / DISCONNECTED)
 * @param needsUserAction apakah pengguna perlu berbuat sesuatu (tombol ke Settings ditampilkan)
 */
data class StepResult(
    val step: Int,
    val title: String,
    val ok: Boolean,
    val blocking: Boolean,
    val needsUserAction: Boolean,
    val message: String,
    val action: StepAction = StepAction.NONE
)
