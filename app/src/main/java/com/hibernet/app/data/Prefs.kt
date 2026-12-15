package com.hibernet.app.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Wrapper SharedPreferences untuk seluruh konfigurasi HIBERNET.
 * Penyimpanan lokal saja - tidak ada data yang dikirim ke server eksternal.
 */
class Prefs private constructor(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    // ---------------- Status Ultra Mode ----------------
    var ultraModeActive: Boolean
        get() = sp.getBoolean(KEY_ULTRA_ACTIVE, false)
        set(value) {
            sp.edit().putBoolean(KEY_ULTRA_ACTIVE, value).apply()
        }

    var sessionStartAt: Long
        get() = sp.getLong(KEY_SESSION_START, 0L)
        set(value) {
            sp.edit().putLong(KEY_SESSION_START, value).apply()
        }

    var sessionStartBattery: Int
        get() = sp.getInt(KEY_SESSION_BATTERY, -1)
        set(value) {
            sp.edit().putInt(KEY_SESSION_BATTERY, value).apply()
        }

    var maxClientsThisSession: Int
        get() = sp.getInt(KEY_SESSION_CLIENTS, 0)
        set(value) {
            sp.edit().putInt(KEY_SESSION_CLIENTS, value).apply()
        }

    var hotspotConfirmedAt: Long
        get() = sp.getLong(KEY_HOTSPOT_CONFIRMED_AT, 0L)
        set(value) {
            sp.edit().putLong(KEY_HOTSPOT_CONFIRMED_AT, value).apply()
        }

    var lastClientSeenAt: Long
        get() = sp.getLong(KEY_LAST_CLIENT_SEEN, 0L)
        set(value) {
            sp.edit().putLong(KEY_LAST_CLIENT_SEEN, value).apply()
        }

    var lowBatteryWarnedLevel: Int
        get() = sp.getInt(KEY_LOW_BATTERY_WARNED, -1)
        set(value) {
            sp.edit().putInt(KEY_LOW_BATTERY_WARNED, value).apply()
        }

    // ---------------- Buku besar restore ----------------
    // Hanya pengaturan yang diubah oleh aplikasi yang akan dipulihkan saat DEACTIVATE.
    var syncDisabledByApp: Boolean
        get() = sp.getBoolean(KEY_SYNC_DISABLED_BY_APP, false)
        set(value) {
            sp.edit().putBoolean(KEY_SYNC_DISABLED_BY_APP, value).apply()
        }

    var syncStateBeforeUltra: Boolean
        get() = sp.getBoolean(KEY_SYNC_BEFORE, true)
        set(value) {
            sp.edit().putBoolean(KEY_SYNC_BEFORE, value).apply()
        }

    var bluetoothDisabledByApp: Boolean
        get() = sp.getBoolean(KEY_BT_DISABLED_BY_APP, false)
        set(value) {
            sp.edit().putBoolean(KEY_BT_DISABLED_BY_APP, value).apply()
        }

    /** Kecerahan sebelum diredupkan HIBERNET (0-255, -1 = tidak diubah). */
    var screenBrightnessBefore: Int
        get() = sp.getInt(KEY_SCREEN_BRIGHTNESS_BEFORE, -1)
        set(value) {
            sp.edit().putInt(KEY_SCREEN_BRIGHTNESS_BEFORE, value).apply()
        }

    /** Mode kecerahan sebelum diubah (1 = otomatis, 0 = manual, -1 = tidak diubah). */
    var brightnessModeBefore: Int
        get() = sp.getInt(KEY_BRIGHTNESS_MODE_BEFORE, -1)
        set(value) {
            sp.edit().putInt(KEY_BRIGHTNESS_MODE_BEFORE, value).apply()
        }

    /** Timeout layar sebelum dipersingkat (ms, -1 = tidak diubah). */
    var screenTimeoutBefore: Int
        get() = sp.getInt(KEY_SCREEN_TIMEOUT_BEFORE, -1)
        set(value) {
            sp.edit().putInt(KEY_SCREEN_TIMEOUT_BEFORE, value).apply()
        }

    // ---------------- Pengaturan pengguna ----------------
    var batteryWarningLevel: Int
        get() = sp.getInt(KEY_BATTERY_WARNING_LEVEL, 20)
        set(value) {
            sp.edit().putInt(KEY_BATTERY_WARNING_LEVEL, value).apply()
        }

    var autoRecovery: Boolean
        get() = sp.getBoolean(KEY_AUTO_RECOVERY, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_RECOVERY, value).apply()
        }

    var notificationsEnabled: Boolean
        get() = sp.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) {
            sp.edit().putBoolean(KEY_NOTIFICATIONS, value).apply()
        }

    var batterySaverGuidance: Boolean
        get() = sp.getBoolean(KEY_SAVER_GUIDANCE, true)
        set(value) {
            sp.edit().putBoolean(KEY_SAVER_GUIDANCE, value).apply()
        }

    var connectionMonitoring: Boolean
        get() = sp.getBoolean(KEY_CONNECTION_MONITORING, true)
        set(value) {
            sp.edit().putBoolean(KEY_CONNECTION_MONITORING, value).apply()
        }

    var autoDisableBluetooth: Boolean
        get() = sp.getBoolean(KEY_AUTO_BLUETOOTH, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_BLUETOOTH, value).apply()
        }

    var autoDisableSync: Boolean
        get() = sp.getBoolean(KEY_AUTO_SYNC, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_SYNC, value).apply()
        }

    /** Redupkan layar otomatis saat Ultra Mode aktif (butuh izin Modify system settings). */
    var autoDimScreen: Boolean
        get() = sp.getBoolean(KEY_AUTO_DIM, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_DIM, value).apply()
        }

    /** Persingkat timeout layar otomatis saat Ultra Mode aktif (butuh izin Modify system settings). */
    var autoShortenScreenTimeout: Boolean
        get() = sp.getBoolean(KEY_AUTO_TIMEOUT, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_TIMEOUT, value).apply()
        }

    var startModeReminder: Boolean
        get() = sp.getBoolean(KEY_START_REMINDER, true)
        set(value) {
            sp.edit().putBoolean(KEY_START_REMINDER, value).apply()
        }

    var startReminderDismissed: Boolean
        get() = sp.getBoolean(KEY_START_REMINDER_DISMISSED, false)
        set(value) {
            sp.edit().putBoolean(KEY_START_REMINDER_DISMISSED, value).apply()
        }

    /** Bersihkan data sesi aktif (dipanggil saat DEACTIVATE atau akhir sesi). */
    fun clearSession() {
        sp.edit()
            .putLong(KEY_SESSION_START, 0L)
            .putInt(KEY_SESSION_BATTERY, -1)
            .putInt(KEY_SESSION_CLIENTS, 0)
            .putLong(KEY_HOTSPOT_CONFIRMED_AT, 0L)
            .putLong(KEY_LAST_CLIENT_SEEN, 0L)
            .putInt(KEY_LOW_BATTERY_WARNED, -1)
            .putBoolean(KEY_SYNC_DISABLED_BY_APP, false)
            .putBoolean(KEY_SYNC_BEFORE, true)
            .putBoolean(KEY_BT_DISABLED_BY_APP, false)
            .putInt(KEY_SCREEN_BRIGHTNESS_BEFORE, -1)
            .putInt(KEY_BRIGHTNESS_MODE_BEFORE, -1)
            .putInt(KEY_SCREEN_TIMEOUT_BEFORE, -1)
            .putBoolean(KEY_START_REMINDER_DISMISSED, false)
            .apply()
    }

    companion object {
        private const val FILE_NAME = "hibernet_prefs"

        private const val KEY_ULTRA_ACTIVE = "ultra_mode_active"
        private const val KEY_SESSION_START = "session_start_at"
        private const val KEY_SESSION_BATTERY = "session_start_battery"
        private const val KEY_SESSION_CLIENTS = "session_max_clients"
        private const val KEY_HOTSPOT_CONFIRMED_AT = "hotspot_confirmed_at"
        private const val KEY_LAST_CLIENT_SEEN = "last_client_seen_at"
        private const val KEY_LOW_BATTERY_WARNED = "low_battery_warned_level"
        private const val KEY_SYNC_DISABLED_BY_APP = "sync_disabled_by_app"
        private const val KEY_SYNC_BEFORE = "sync_state_before"
        private const val KEY_BT_DISABLED_BY_APP = "bt_disabled_by_app"
        private const val KEY_SCREEN_BRIGHTNESS_BEFORE = "screen_brightness_before"
        private const val KEY_BRIGHTNESS_MODE_BEFORE = "brightness_mode_before"
        private const val KEY_SCREEN_TIMEOUT_BEFORE = "screen_timeout_before"
        private const val KEY_BATTERY_WARNING_LEVEL = "battery_warning_level"
        private const val KEY_AUTO_RECOVERY = "auto_recovery"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_SAVER_GUIDANCE = "battery_saver_guidance"
        private const val KEY_CONNECTION_MONITORING = "connection_monitoring"
        private const val KEY_AUTO_BLUETOOTH = "auto_disable_bluetooth"
        private const val KEY_AUTO_SYNC = "auto_disable_sync"
        private const val KEY_AUTO_DIM = "auto_dim_screen"
        private const val KEY_AUTO_TIMEOUT = "auto_shorten_screen_timeout"
        private const val KEY_START_REMINDER = "start_mode_reminder"
        private const val KEY_START_REMINDER_DISMISSED = "start_reminder_dismissed"

        @Volatile
        private var instance: Prefs? = null

        fun get(context: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(context).also { instance = it }
            }
    }
}
