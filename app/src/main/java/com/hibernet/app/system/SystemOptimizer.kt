package com.hibernet.app.system

import android.bluetooth.BluetoothManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * SystemOptimizer HIBERNET - optimasi daya tingkat PERANGKAT (bukan hanya aplikasi).
 *
 * Semua operasi di sini memakai API publik Android tanpa root:
 * - Master auto-sync  : ContentResolver.setMasterSyncAutomatically (WRITE_SYNC_SETTINGS).
 * - Bluetooth         : BluetoothAdapter.disable() hanya masih diizinkan di Android 10-11 (API <= 30).
 * - Layar             : kecerahan + timeout via Settings.System (butuh izin khusus WRITE_SETTINGS
 *                       yang pengguna berikan lewat "Modify system settings").
 * - Battery Saver     : hanya status (read-only); penyalaan lewat panel resmi Android.
 * - Battery optimization: status + permintaan pengecualian yang diinisiasi pengguna.
 *
 * Yang TIDAK dilakukan modul ini (batasan resmi, dijujuri di UI):
 * - Menyalakan/mematikan hotspot, mobile data, NFC, atau Battery Saver secara programatik.
 * - Menggunakan root, exploit, hidden API, atau Accessibility Service.
 */
object SystemOptimizer {

    // ---------------------------------------------------------------- master sync

    fun isMasterSyncOn(resolver: ContentResolver): Boolean = try {
        ContentResolver.getMasterSyncAutomatically()
    } catch (t: Throwable) {
        true
    }

    fun setMasterSync(resolver: ContentResolver, on: Boolean): Boolean = try {
        ContentResolver.setMasterSyncAutomatically(on)
        true
    } catch (t: Throwable) {
        false
    }

    // ---------------------------------------------------------------- Bluetooth

    /** Bluetooth masih bisa dimatikan programatik oleh aplikasi biasa di Android 10-11 (API <= 30). */
    fun canToggleBluetooth(): Boolean = Build.VERSION.SDK_INT <= 30

    fun isBluetoothOn(context: Context): Boolean {
        if (!canToggleBluetooth()) return false
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.isEnabled ?: false
        } catch (t: Throwable) {
            false
        }
    }

    fun setBluetooth(context: Context, on: Boolean): Boolean {
        if (!canToggleBluetooth()) return false
        return try {
            val adapter =
                (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                    ?: return false
            if (on) adapter.enable() else adapter.disable()
            true
        } catch (t: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- layar (butuh WRITE_SETTINGS)

    fun canWriteSettings(context: Context): Boolean = try {
        // WRITE_SETTINGS adalah izin khusus "appop": diverifikasi lewat Settings.System.canWrite
        Settings.System.canWrite(context)
    } catch (t: Throwable) {
        false
    }

    /** Kecerahan 0..255, atau null bila tidak terbaca. */
    fun currentBrightness(context: Context): Int? = try {
        val v = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        v.coerceIn(0, 255)
    } catch (t: Throwable) {
        null
    }

    /** 1 = kecerahan otomatis (adaptive), 0 = manual. */
    fun currentBrightnessMode(context: Context): Int? = try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
    } catch (t: Throwable) {
        null
    }

    fun setBrightness(context: Context, value: Int): Boolean = try {
        Settings.System.putInt(
            context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(0, 255)
        )
        true
    } catch (t: Throwable) {
        false
    }

    fun setBrightnessMode(context: Context, mode: Int): Boolean = try {
        Settings.System.putInt(
            context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode
        )
        true
    } catch (t: Throwable) {
        false
    }

    /** Timeout layar dalam milidetik, atau null bila tidak terbaca. */
    fun currentScreenTimeout(context: Context): Int? = try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
    } catch (t: Throwable) {
        null
    }

    fun setScreenTimeout(context: Context, ms: Int): Boolean = try {
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        true
    } catch (t: Throwable) {
        false
    }

    // ---------------------------------------------------------------- daya (read-only)

    fun isPowerSaveMode(context: Context): Boolean = try {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
    } catch (t: Throwable) {
        false
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean = try {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)
    } catch (t: Throwable) {
        false
    }

    // ---------------------------------------------------------------- pintasan Settings (publik)

    private const val FLAG = Intent.FLAG_ACTIVITY_NEW_TASK

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(FLAG))
        true
    } catch (t: Throwable) {
        false
    }

    fun openWriteSettings(context: Context): Boolean = try {
        start(
            context,
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    } catch (t: Throwable) {
        false
    }

    /** Halaman Battery Saver. Panel khusus Settings.Panel.ACTION_BATTERY_SAVER TIDAK ADA di
     *  API publik (hanya panel Internet/Wi-Fi/NFC/Volume), jadi memakai halaman resmi Battery Saver. */
    fun openBatterySaverPanel(context: Context): Boolean = try {
        start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
    } catch (t: Throwable) {
        false
    }

    fun openBatterySaverSettings(context: Context): Boolean =
        openBatterySaverPanel(context) || openAndroidSettings(context)

    /** Data Saver tidak punya konstanta publik di API 34 - pakai action literal yang memang
     *  didaftarkan aplikasi Settings Android (fallback ke Settings umum bila ditolak). */
    fun openDataSaverSettings(context: Context): Boolean =
        start(context, Intent("android.settings.DATA_SAVER_SETTINGS")) ||
            openAndroidSettings(context)

    fun openDisplaySettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_DISPLAY_SETTINGS)) ||
            openAndroidSettings(context)

    fun openLocationSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) ||
            openAndroidSettings(context)

    fun openNfcSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_NFC_SETTINGS)) ||
            openAndroidSettings(context)

    fun openBluetoothSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) ||
            openAndroidSettings(context)

    fun openAndroidSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_SETTINGS))

    // ---------------------------------------------------------------- pintasan Samsung (One UI)

    /**
     * Samsung Device Care memakai nama package/activity milik One UI. Nama ini bisa berbeda antar
     * versi One UI, jadi setiap pintasan memakai rantai kandidat dan SELALU punya fallback ke
     * Settings Android umum. Tidak ada akses ilegal - hanya meluncurkan halaman pengaturan resmi.
     */
    private fun tryCandidates(context: Context, candidates: List<Intent>): Boolean {
        for (i in candidates) {
            if (start(context, i)) return true
        }
        return false
    }

    private fun samsungAction(action: String): Intent = Intent(action)

    private fun samsungComponent(cls: String): Intent = try {
        Intent().setClassName("com.samsung.android.sm", cls)
    } catch (t: Throwable) {
        Intent()
    }

    /** Device Care (Perawatan perangkat) - pusat baterai One UI. */
    fun openSamsungDeviceCare(context: Context): Boolean =
        tryCandidates(
            context,
            listOf(
                samsungAction("com.samsung.android.sm.ui.DeviceCareEntry"),
                samsungComponent("com.samsung.android.sm.ui.DeviceCareActivity"),
                samsungAction("com.samsung.android.sm.ui"),
                samsungComponent("com.samsung.android.sm.ui.care.BodyActivity")
            )
        ) || openBatterySaverSettings(context)

    /** Halaman Battery di dalam Device Care. */
    fun openSamsungBattery(context: Context): Boolean =
        tryCandidates(
            context,
            listOf(
                samsungAction("com.samsung.android.sm.ui.battery"),
                samsungComponent("com.samsung.android.sm.ui.battery.BatteryActivity"),
                samsungComponent("com.samsung.android.sm.ui.battery")
            )
        ) || openSamsungDeviceCare(context)

    /** Samsung Power Saving Mode (pemilihan profil hemat daya). */
    fun openSamsungPowerMode(context: Context): Boolean =
        tryCandidates(
            context,
            listOf(
                samsungAction("com.samsung.android.sm.ui.powermode"),
                samsungComponent("com.samsung.android.sm.ui.powermode.PowerModeActivity"),
                samsungComponent("com.samsung.android.sm.ui.powermode")
            )
        ) || openBatterySaverSettings(context)

    /**
     * Background usage limits / Sleeping apps / Deep sleeping apps
     * (terletak di Device Care > Battery > Batas penggunaan latar belakang).
     */
    fun openSamsungAppPowerManagement(context: Context): Boolean =
        tryCandidates(
            context,
            listOf(
                samsungAction("com.samsung.android.sm.ui.app.powermanagement"),
                samsungComponent("com.samsung.android.sm.ui.app.powermanagement.AppPowerManagementActivity"),
                samsungComponent("com.samsung.android.sm.ui.app.powermanagement")
            )
        ) || openSamsungBattery(context)

    /** Halaman penggunaan baterai per aplikasi milik One UI. */
    fun openSamsungBatteryUsage(context: Context): Boolean =
        tryCandidates(
            context,
            listOf(
                samsungAction("com.samsung.android.sm.ui.battery.usage"),
                samsungComponent("com.samsung.android.sm.ui.battery.usage.BatteryUsageActivity")
            )
        ) || openSamsungBattery(context)
}
