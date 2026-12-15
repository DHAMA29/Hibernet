package com.hibernet.app.engine

import android.bluetooth.BluetoothManager
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.hibernet.app.R
import com.hibernet.app.battery.BatteryMonitor
import com.hibernet.app.data.HistoryStore
import com.hibernet.app.data.Prefs
import com.hibernet.app.data.SessionRecord
import com.hibernet.app.hotspot.HotspotManager
import com.hibernet.app.hotspot.HotspotState
import com.hibernet.app.service.HotspotService
import com.hibernet.app.system.SystemOptimizer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ultra Mode Activation Engine.
 *
 * Menjalankan 7 langkah aktivasi secara bertahap di background thread (satu executor),
 * lalu mengirim hasil langkah dan perubahan status ke listener di main thread.
 *
 * Prinsip:
 * - Hanya mengubah pengaturan yang diizinkan Android tanpa root (master sync, Bluetooth di API 29-30).
 * - Pengaturan yang tidak bisa diubah programatik (mobile data, hotspot, NFC, battery saver)
 *   dilaporkan sebagai butuh tindakan pengguna dengan tombol menuju Settings.
 * - Saat DEACTIVATE, hanya pengaturan yang diubah aplikasi yang dipulihkan.
 */
class UltraModeEngine private constructor(context: Context) {

    interface Listener {
        fun onStepUpdate(step: Int, total: Int, title: String)
        fun onStepResult(result: StepResult)
        fun onStatusChanged(status: UltraModeStatus)
    }

    private val appContext: Context = context.applicationContext
    private val prefs: Prefs = Prefs.get(appContext)
    private val hotspot: HotspotManager = HotspotManager(appContext)
    private val battery: BatteryMonitor = BatteryMonitor(appContext)
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val activating = AtomicBoolean(false)

    @Volatile
    var status: UltraModeStatus = UltraModeStatus.READY
        private set

    // ---------------------------------------------------------------- listeners

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun emit(newStatus: UltraModeStatus) {
        status = newStatus
        mainHandler.post {
            for (l in listeners) {
                try {
                    l.onStatusChanged(newStatus)
                } catch (t: Throwable) {
                    // jangan biarkan satu listener merusak yang lain
                }
            }
        }
    }

    private fun publishStep(step: Int, titleRes: Int) {
        mainHandler.post {
            for (l in listeners) {
                try {
                    l.onStepUpdate(step, TOTAL_STEPS, appContext.getString(titleRes))
                } catch (t: Throwable) {
                }
            }
        }
    }

    private fun publishResult(result: StepResult) {
        mainHandler.post {
            for (l in listeners) {
                try {
                    l.onStepResult(result)
                } catch (t: Throwable) {
                }
            }
        }
    }

    private fun s(res: Int): String = appContext.getString(res)

    // ---------------------------------------------------------------- pemeriksaan jaringan

    /** Mobile data dianggap "naik" bila data connection tersambung atau ada jaringan seluler berkemampuan internet. */
    fun isMobileDataUp(): Boolean {
        return try {
            val tm = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (tm != null && tm.dataState == TelephonyManager.DATA_CONNECTED) {
                return true
            }
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return false
            cm.allNetworks.any { n ->
                val caps = cm.getNetworkCapabilities(n)
                caps != null &&
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        } catch (t: Throwable) {
            false
        }
    }

    /** Internet terverifikasi (captive portal terlewati) menurut ConnectivityManager. */
    fun isInternetValidated(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (t: Throwable) {
            false
        }
    }

    fun isAirplaneModeOn(): Boolean {
        return try {
            Settings.Global.getInt(
                appContext.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON, 0
            ) == 1
        } catch (t: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- pemeriksaan izin & sistem

    fun areNotificationsGranted(): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                appContext, android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(appContext.packageName)
        } catch (t: Throwable) {
            false
        }
    }

    private fun isPowerSaveMode(): Boolean {
        return try {
            (appContext.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        } catch (t: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- aktivasi

    fun activate() {
        if (prefs.ultraModeActive) return
        if (!activating.compareAndSet(false, true)) return

        emit(UltraModeStatus.ACTIVATING)

        executor.execute {
            val results = ArrayList<StepResult>(TOTAL_STEPS)
            try {
                // ---------- STEP 1: Periksa status Mobile Data ----------
                publishStep(1, R.string.step_1_title)
                val airplane = isAirplaneModeOn()
                val dataUp = isMobileDataUp()
                results.add(
                    if (dataUp) {
                        StepResult(1, s(R.string.step_1_title), ok = true, blocking = true,
                            needsUserAction = false, message = s(R.string.step_1_ok))
                    } else {
                        StepResult(1, s(R.string.step_1_title), ok = false, blocking = true,
                            needsUserAction = true,
                            message = if (airplane) s(R.string.step_1_airplane) else s(R.string.step_1_off),
                            action = StepAction.OPEN_DATA_SETTINGS)
                    }
                )
                publishResult(results.last())
                if (!continueActivation()) return@execute

                // ---------- STEP 2: Periksa status Wi-Fi Hotspot ----------
                publishStep(2, R.string.step_2_title)
                val hs = hotspot.checkState(prefs)
                val step2message = when (hs.source) {
                    HotspotState.Source.CLIENTS_SEEN -> s(R.string.step_2_ok_clients)
                    HotspotState.Source.SYSTEM_DETECTED -> s(R.string.step_2_ok_system)
                    HotspotState.Source.USER_CONFIRMED -> s(R.string.step_2_ok_user)
                    HotspotState.Source.NOT_CONFIRMED -> s(R.string.step_2_off)
                }
                results.add(
                    StepResult(2, s(R.string.step_2_title), ok = hs.confirmed, blocking = true,
                        needsUserAction = !hs.confirmed, message = step2message,
                        action = if (hs.confirmed) StepAction.NONE else StepAction.OPEN_HOTSPOT_SETTINGS)
                )
                publishResult(results.last())
                if (!continueActivation()) return@execute

                // ---------- STEP 3: Periksa izin aplikasi ----------
                publishStep(3, R.string.step_3_title)
                val notifOk = areNotificationsGranted()
                val battOptOk = isIgnoringBatteryOptimizations()
                val advisories = mutableListOf<String>()
                if (prefs.notificationsEnabled && !notifOk) {
                    advisories.add(s(R.string.step_3_notif_missing))
                }
                if (!battOptOk) {
                    advisories.add(s(R.string.step_3_battopt_advice))
                }
                val step3Action = when {
                    prefs.notificationsEnabled && !notifOk -> StepAction.OPEN_APP_NOTIFICATION_SETTINGS
                    !battOptOk -> StepAction.REQUEST_BATTERY_OPTIMIZATION
                    else -> StepAction.NONE
                }
                results.add(
                    StepResult(3, s(R.string.step_3_title), ok = true, blocking = false,
                        needsUserAction = advisories.isNotEmpty(),
                        message = if (advisories.isEmpty()) s(R.string.step_3_ok)
                        else advisories.joinToString("\n"),
                        action = step3Action)
                )
                publishResult(results.last())
                if (!continueActivation()) return@execute

                // ---------- STEP 4: Periksa status Battery Saver ----------
                publishStep(4, R.string.step_4_title)
                val saverOn = isPowerSaveMode()
                val saverAdvice = prefs.batterySaverGuidance && !saverOn
                results.add(
                    StepResult(4, s(R.string.step_4_title), ok = true, blocking = false,
                        needsUserAction = saverAdvice,
                        message = if (saverOn) s(R.string.step_4_ok) else s(R.string.step_4_advice),
                        action = if (saverAdvice) StepAction.OPEN_BATTERY_SAVER_PANEL else StepAction.NONE)
                )
                publishResult(results.last())
                if (!continueActivation()) return@execute

                // ---------- STEP 5: Terapkan konfigurasi hemat daya ----------
                publishStep(5, R.string.step_5_title)
                val step5 = applyPowerConfigs()
                results.add(step5)
                publishResult(step5)
                if (!continueActivation()) return@execute

                // ---------- STEP 6: Jalankan monitoring service ----------
                publishStep(6, R.string.step_6_title)
                val step6 = startMonitoring()
                results.add(step6)
                publishResult(step6)
                if (!continueActivation()) return@execute

                // ---------- STEP 7: Simpan status Ultra Mode ----------
                publishStep(7, R.string.step_7_title)
                persistActivation()
                val step7 = StepResult(7, s(R.string.step_7_title), ok = true, blocking = true,
                    needsUserAction = false, message = s(R.string.step_7_ok))
                results.add(step7)
                publishResult(step7)

                val finalStatus = computeStatus(results)
                emit(finalStatus)
            } catch (t: Throwable) {
                emit(UltraModeStatus.ERROR)
            } finally {
                activating.set(false)
            }
        }
    }

    private fun continueActivation(): Boolean = activating.get()

    private fun computeStatus(results: List<StepResult>): UltraModeStatus {
        val dataOk = results.firstOrNull { it.step == 1 }?.ok ?: false
        val hotspotOk = results.firstOrNull { it.step == 2 }?.ok ?: false
        return when {
            !dataOk -> UltraModeStatus.DISCONNECTED
            hotspotOk -> UltraModeStatus.ACTIVE
            else -> UltraModeStatus.PARTIALLY_ACTIVE
        }
    }

    /**
     * STEP 5: menerapkan konfigurasi hemat daya tingkat perangkat yang legal untuk aplikasi biasa:
     * - Master auto-sync (izin normal WRITE_SYNC_SETTINGS)
     * - Bluetooth (Android 10-11 saja)
     * - Kecerahan + timeout layar (butuh izin khusus WRITE_SETTINGS yang diberikan pengguna)
     * Semua perubahan dicatat di buku besar Prefs dan dipulihkan saat DEACTIVATE.
     */
    private fun applyPowerConfigs(): StepResult {
        val applied = mutableListOf<String>()
        var needsAction = false
        var action = StepAction.NONE

        if (prefs.autoDisableSync) {
            val before = try {
                ContentResolver.getMasterSyncAutomatically()
            } catch (t: Throwable) {
                false
            }
            if (before) {
                if (SystemOptimizer.setMasterSync(appContext.contentResolver, false)) {
                    prefs.syncDisabledByApp = true
                    prefs.syncStateBeforeUltra = true
                    applied.add(s(R.string.step_5_sync_applied))
                } else {
                    applied.add(s(R.string.step_5_sync_failed))
                }
            } else {
                applied.add(s(R.string.step_5_sync_already_off))
            }
        }

        if (prefs.autoDisableBluetooth) {
            if (SystemOptimizer.canToggleBluetooth()) {
                if (SystemOptimizer.isBluetoothOn(appContext)) {
                    if (SystemOptimizer.setBluetooth(appContext, false)) {
                        prefs.bluetoothDisabledByApp = true
                        applied.add(s(R.string.step_5_bt_applied))
                    } else {
                        applied.add(s(R.string.step_5_bt_manual))
                        needsAction = true
                        action = StepAction.OPEN_BLUETOOTH_SETTINGS
                    }
                } else {
                    applied.add(s(R.string.step_5_bt_already_off))
                }
            } else {
                applied.add(s(R.string.step_5_bt_manual))
            }
        }

        if (prefs.autoDimScreen || prefs.autoShortenScreenTimeout) {
            if (SystemOptimizer.canWriteSettings(appContext)) {
                if (prefs.autoDimScreen) {
                    val brightness = SystemOptimizer.currentBrightness(appContext)
                    val mode = SystemOptimizer.currentBrightnessMode(appContext)
                    if (brightness != null && brightness > BRIGHTNESS_TARGET) {
                        // Kecerahan otomatis (adaptive) menimpa nilai manual - pindah ke manual, catat untuk restore
                        if (mode != null && mode != android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
                            SystemOptimizer.setBrightnessMode(
                                appContext, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                            )
                            prefs.brightnessModeBefore = mode
                        }
                        if (SystemOptimizer.setBrightness(appContext, BRIGHTNESS_TARGET)) {
                            prefs.screenBrightnessBefore = brightness
                            applied.add(s(R.string.step_5_screen_dim))
                        }
                    } else {
                        applied.add(s(R.string.step_5_screen_dim_already))
                    }
                }
                if (prefs.autoShortenScreenTimeout) {
                    val timeout = SystemOptimizer.currentScreenTimeout(appContext)
                    if (timeout != null && timeout > SCREEN_TIMEOUT_TARGET_MS) {
                        if (SystemOptimizer.setScreenTimeout(appContext, SCREEN_TIMEOUT_TARGET_MS)) {
                            prefs.screenTimeoutBefore = timeout
                            applied.add(
                                appContext.getString(
                                    R.string.step_5_screen_timeout, SCREEN_TIMEOUT_TARGET_MS / 1000
                                )
                            )
                        }
                    } else {
                        applied.add(s(R.string.step_5_screen_timeout_already))
                    }
                }
            } else {
                applied.add(s(R.string.step_5_screen_needs_write))
                needsAction = true
                if (action == StepAction.NONE) action = StepAction.OPEN_WRITE_SETTINGS
            }
        }

        val message = if (applied.isEmpty()) s(R.string.step_5_none) else applied.joinToString("\n")
        return StepResult(5, s(R.string.step_5_title), ok = true, blocking = false,
            needsUserAction = needsAction,
            message = message,
            action = action)
    }

    private fun startMonitoring(): StepResult {
        return if (prefs.connectionMonitoring) {
            val ok = try {
                HotspotService.start(appContext)
                true
            } catch (t: Throwable) {
                false
            }
            StepResult(6, s(R.string.step_6_title), ok = ok, blocking = false, needsUserAction = false,
                message = s(if (ok) R.string.step_6_ok else R.string.step_6_failed))
        } else {
            StepResult(6, s(R.string.step_6_title), ok = true, blocking = false, needsUserAction = false,
                message = s(R.string.step_6_disabled))
        }
    }

    private fun persistActivation() {
        prefs.ultraModeActive = true
        prefs.sessionStartAt = System.currentTimeMillis()
        prefs.sessionStartBattery = battery.percent()
        prefs.maxClientsThisSession = hotspot.clientCount().coerceAtLeast(0)
        prefs.startReminderDismissed = false
        prefs.lowBatteryWarnedLevel = -1
    }

    // ---------------------------------------------------------------- konfirmasi & refresh

    /** Dipanggil ketika pengguna menekan "Sudah Aktif" pada dialog/banner hotspot. */
    fun confirmHotspotManually() {
        executor.execute {
            prefs.hotspotConfirmedAt = System.currentTimeMillis()
            refreshInternal()
        }
    }

    /** Hitung ulang status berdasarkan kondisi jaringan sekarang. Dipanggil oleh service dan UI. */
    fun refreshStatus() {
        executor.execute {
            refreshInternal()
        }
    }

    private fun refreshInternal() {
        if (!prefs.ultraModeActive) {
            emit(UltraModeStatus.READY)
            return
        }
        val hs = hotspot.checkState(prefs)
        val dataUp = isMobileDataUp()
        emit(computeStatus(dataUp, hs.confirmed))
    }

    private fun computeStatus(dataUp: Boolean, hotspotConfirmed: Boolean): UltraModeStatus = when {
        !dataUp -> UltraModeStatus.DISCONNECTED
        hotspotConfirmed -> UltraModeStatus.ACTIVE
        else -> UltraModeStatus.PARTIALLY_ACTIVE
    }

    // ---------------------------------------------------------------- deaktivasi (Emergency Exit)

    /**
     * Emergency Exit:
     * 1. Hentikan monitoring service.
     * 2. Pulihkan HANYA pengaturan yang diubah aplikasi (sync, Bluetooth).
     * 3. Finalisasi riwayat sesi.
     * 4. Hapus status Ultra Mode.
     * Tidak mengaktifkan ulang Wi-Fi, GPS, atau fitur yang memang dimatikan pengguna sendiri.
     */
    fun deactivate() {
        activating.set(false) // batalkan aktivasi yang sedang berjalan (jika ada)
        executor.execute {
            try {
                HotspotService.stop(appContext)
                restorePowerConfigs()
                finalizeSession()
                prefs.ultraModeActive = false
                emit(UltraModeStatus.READY)
            } catch (t: Throwable) {
                emit(UltraModeStatus.ERROR)
            }
        }
    }

    private fun restorePowerConfigs() {
        if (prefs.syncDisabledByApp) {
            try {
                ContentResolver.setMasterSyncAutomatically(prefs.syncStateBeforeUltra)
            } catch (t: Throwable) {
            }
            prefs.syncDisabledByApp = false
        }
        if (prefs.bluetoothDisabledByApp && Build.VERSION.SDK_INT <= 30) {
            try {
                val bm = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val adapter = bm?.adapter
                if (adapter != null && !adapter.isEnabled) {
                    adapter.enable()
                }
            } catch (t: Throwable) {
            }
            prefs.bluetoothDisabledByApp = false
        }
        // Pulihkan layar HANYA bila HIBERNET yang mengubahnya (buku besar restore)
        if (prefs.screenBrightnessBefore >= 0) {
            SystemOptimizer.setBrightness(appContext, prefs.screenBrightnessBefore)
            prefs.screenBrightnessBefore = -1
        }
        if (prefs.brightnessModeBefore >= 0) {
            SystemOptimizer.setBrightnessMode(appContext, prefs.brightnessModeBefore)
            prefs.brightnessModeBefore = -1
        }
        if (prefs.screenTimeoutBefore > 0) {
            SystemOptimizer.setScreenTimeout(appContext, prefs.screenTimeoutBefore)
            prefs.screenTimeoutBefore = -1
        }
    }

    private fun finalizeSession() {
        val start = prefs.sessionStartAt
        if (start > 0L) {
            val endAt = System.currentTimeMillis()
            HistoryStore.add(
                appContext,
                SessionRecord(
                    startedAt = start,
                    endedAt = endAt,
                    durationMs = endAt - start,
                    startBattery = prefs.sessionStartBattery,
                    endBattery = battery.percent(),
                    maxClients = prefs.maxClientsThisSession
                )
            )
        }
        prefs.clearSession()
    }

    // ---------------------------------------------------------------- pemulihan setelah boot

    /**
     * Dipanggil BootReceiver ketika Ultra Mode sebelumnya aktif.
     * CATATAN JUJUR: hotspot TIDAK bisa diaktifkan otomatis oleh aplikasi biasa setelah restart;
     * yang dilakukan di sini adalah memulihkan konfigurasi aplikasi dan menampilkan notifikasi pengingat.
     */
    fun onBootRestore() {
        executor.execute {
            try {
                // Terapkan kembali konfigurasi yang dikelola aplikasi (sync di-reset Android saat boot)
                if (prefs.autoDisableSync) {
                    val current = try {
                        ContentResolver.getMasterSyncAutomatically()
                    } catch (t: Throwable) {
                        false
                    }
                    if (current) {
                        try {
                            ContentResolver.setMasterSyncAutomatically(false)
                            prefs.syncDisabledByApp = true
                            prefs.syncStateBeforeUltra = true
                        } catch (t: Throwable) {
                        }
                    }
                }
                refreshInternal()
            } catch (t: Throwable) {
            }
        }
    }

    /** Akhiri sesi dengan rapi saat boot (dipakai bila Auto Recovery dimatikan pengguna). */
    fun endSessionAfterBoot() {
        executor.execute {
            try {
                finalizeSession()
                prefs.ultraModeActive = false
                emit(UltraModeStatus.READY)
            } catch (t: Throwable) {
            }
        }
    }

    companion object {
        const val TOTAL_STEPS = 7

        /** Target kecerahan saat Ultra Mode (0-255, sekitar 40%). */
        const val BRIGHTNESS_TARGET = 100

        /** Target timeout layar saat Ultra Mode: 30 detik. */
        const val SCREEN_TIMEOUT_TARGET_MS = 30_000

        @Volatile
        private var instance: UltraModeEngine? = null

        fun getInstance(context: Context): UltraModeEngine =
            instance ?: synchronized(this) {
                instance ?: UltraModeEngine(context).also { instance = it }
            }
    }
}
