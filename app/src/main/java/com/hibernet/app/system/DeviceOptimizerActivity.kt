package com.hibernet.app.system

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.hibernet.app.R
import com.hibernet.app.data.Prefs
import com.hibernet.app.databinding.ActivityDeviceOptimizerBinding
import com.hibernet.app.util.SettingsIntents

/**
 * Device Optimizer: pusat optimasi daya tingkat perangkat HIBERNET.
 *
 * Halaman ini melakukan dua hal:
 * 1. KONTROL NYATA (tanpa root) atas pengaturan yang diizinkan Android:
 *    master sync, Bluetooth (Android 10-11), kecerahan + timeout layar (dengan izin
 *    WRITE_SETTINGS yang diberikan pengguna), dan permintaan pengecualian battery optimization.
 * 2. PANDUAN TERPADU Samsung Android 10: pintasan ke Power Saving Mode, Device Care/Battery,
 *    Adaptive Battery, Background usage limits (Sleeping/Deep sleeping apps), Data Saver,
 *    Lokasi, dan NFC - masing-masing dengan instruksi singkat dan fallback bila pintasan
 *    One UI tidak tersedia.
 */
class DeviceOptimizerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDeviceOptimizerBinding
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDeviceOptimizerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs.get(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        // ---------- kontrol langsung ----------
        binding.btnSync.setOnClickListener {
            val target = !SystemOptimizer.isMasterSyncOn(contentResolver)
            val ok = SystemOptimizer.setMasterSync(contentResolver, target)
            toast(if (ok) R.string.opt_sync_done else R.string.opt_sync_failed)
            render()
        }
        binding.btnBluetooth.setOnClickListener {
            val target = !SystemOptimizer.isBluetoothOn(this)
            val ok = SystemOptimizer.setBluetooth(this, target)
            toast(if (ok) R.string.opt_bt_done else R.string.opt_bt_failed)
            render()
        }

        // ---------- perilaku otomatis saat Ultra Mode ----------
        binding.swAutoDim.isChecked = prefs.autoDimScreen
        binding.swAutoDim.setOnCheckedChangeListener { _, checked ->
            prefs.autoDimScreen = checked
            if (checked && !SystemOptimizer.canWriteSettings(this)) {
                toast(R.string.opt_screen_needs_write)
            }
        }
        binding.swAutoTimeout.isChecked = prefs.autoShortenScreenTimeout
        binding.swAutoTimeout.setOnCheckedChangeListener { _, checked ->
            prefs.autoShortenScreenTimeout = checked
            if (checked && !SystemOptimizer.canWriteSettings(this)) {
                toast(R.string.opt_screen_needs_write)
            }
        }
        binding.btnGrantWrite.setOnClickListener { SystemOptimizer.openWriteSettings(this) }
        binding.btnApplyScreenNow.setOnClickListener { applyScreenNow() }
        binding.btnRestoreScreenNow.setOnClickListener { restoreScreenNow() }

        // ---------- daya ----------
        binding.btnBattOpt.setOnClickListener {
            if (SystemOptimizer.isIgnoringBatteryOptimizations(this)) {
                toast(R.string.batt_opt_already)
            } else {
                SettingsIntents.requestIgnoreBatteryOptimizations(this)
            }
        }
        binding.btnSaver.setOnClickListener { SystemOptimizer.openBatterySaverPanel(this) }

        // ---------- pintasan Samsung & Android ----------
        binding.btnSamsungPower.setOnClickListener { SystemOptimizer.openSamsungPowerMode(this) }
        binding.btnSamsungBattery.setOnClickListener { SystemOptimizer.openSamsungBattery(this) }
        binding.btnSamsungAdaptive.setOnClickListener { SystemOptimizer.openSamsungBattery(this) }
        binding.btnSamsungSleeping.setOnClickListener { SystemOptimizer.openSamsungAppPowerManagement(this) }
        binding.btnDataSaver.setOnClickListener { SystemOptimizer.openDataSaverSettings(this) }
        binding.btnDisplay.setOnClickListener { SystemOptimizer.openDisplaySettings(this) }
        binding.btnLocation.setOnClickListener { SystemOptimizer.openLocationSettings(this) }
        binding.btnNfc.setOnClickListener { SystemOptimizer.openNfcSettings(this) }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun applyScreenNow() {
        if (!SystemOptimizer.canWriteSettings(this)) {
            toast(R.string.opt_screen_needs_write)
            SystemOptimizer.openWriteSettings(this)
            return
        }
        val applied = mutableListOf<String>()

        val brightness = SystemOptimizer.currentBrightness(this)
        val mode = SystemOptimizer.currentBrightnessMode(this)
        if (brightness != null && brightness > BRIGHTNESS_TARGET) {
            if (mode != null && mode != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
                SystemOptimizer.setBrightnessMode(this, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                prefs.brightnessModeBefore = mode
            }
            if (SystemOptimizer.setBrightness(this, BRIGHTNESS_TARGET)) {
                prefs.screenBrightnessBefore = brightness
                applied.add(getString(R.string.opt_dim_done))
            }
        }

        val timeout = SystemOptimizer.currentScreenTimeout(this)
        if (timeout != null && timeout > TIMEOUT_TARGET_MS) {
            if (SystemOptimizer.setScreenTimeout(this, TIMEOUT_TARGET_MS)) {
                prefs.screenTimeoutBefore = timeout
                applied.add(getString(R.string.opt_timeout_done, TIMEOUT_TARGET_MS / 1000))
            }
        }

        toast(if (applied.isEmpty()) R.string.opt_screen_already_ok else R.string.opt_screen_applied)
        render()
    }

    private fun restoreScreenNow() {
        val restored = mutableListOf<String>()
        if (prefs.screenBrightnessBefore >= 0) {
            if (SystemOptimizer.setBrightness(this, prefs.screenBrightnessBefore)) {
                restored.add(getString(R.string.opt_restore_dim))
            }
            prefs.screenBrightnessBefore = -1
        }
        if (prefs.brightnessModeBefore >= 0) {
            SystemOptimizer.setBrightnessMode(this, prefs.brightnessModeBefore)
            prefs.brightnessModeBefore = -1
        }
        if (prefs.screenTimeoutBefore > 0) {
            if (SystemOptimizer.setScreenTimeout(this, prefs.screenTimeoutBefore)) {
                restored.add(getString(R.string.opt_restore_timeout))
            }
            prefs.screenTimeoutBefore = -1
        }
        toast(
            if (restored.isEmpty()) R.string.opt_restore_none
            else R.string.opt_restore_done
        )
        render()
    }

    private fun render() {
        // Sync
        val syncOn = SystemOptimizer.isMasterSyncOn(contentResolver)
        binding.valueSync.text = getString(if (syncOn) R.string.value_active else R.string.value_inactive)
        setDot(binding.dotSync, if (syncOn) R.color.yellow else R.color.green)
        binding.btnSync.text = getString(if (syncOn) R.string.opt_turn_off else R.string.opt_turn_on)

        // Bluetooth
        if (SystemOptimizer.canToggleBluetooth()) {
            val btOn = SystemOptimizer.isBluetoothOn(this)
            binding.rowBluetooth.isVisible = true
            binding.valueBluetooth.text =
                getString(if (btOn) R.string.value_active else R.string.value_inactive)
            setDot(binding.dotBluetooth, if (btOn) R.color.yellow else R.color.green)
            binding.btnBluetooth.text =
                getString(if (btOn) R.string.opt_turn_off else R.string.opt_turn_on)
        } else {
            binding.rowBluetooth.isVisible = false
        }

        // Layar
        val brightness = SystemOptimizer.currentBrightness(this)
        val timeout = SystemOptimizer.currentScreenTimeout(this)
        val canWrite = SystemOptimizer.canWriteSettings(this)
        binding.valueScreen.text =
            if (brightness != null && timeout != null)
                getString(R.string.opt_screen_value, brightness * 100 / 255, timeout / 1000)
            else getString(R.string.value_unknown)
        setDot(binding.dotScreen, if (canWrite) R.color.green else R.color.yellow)
        binding.textWriteStatus.setText(
            if (canWrite) R.string.opt_write_granted else R.string.opt_write_missing
        )
        binding.textWriteStatus.setTextColor(
            ContextCompat.getColor(this, if (canWrite) R.color.green else R.color.yellow)
        )
        binding.btnGrantWrite.isVisible = !canWrite

        // Battery optimization
        val battOk = SystemOptimizer.isIgnoringBatteryOptimizations(this)
        binding.valueBattOpt.setText(
            if (battOk) R.string.batt_opt_status_ok_short else R.string.batt_opt_status_no_short
        )
        setDot(binding.dotBattOpt, if (battOk) R.color.green else R.color.yellow)

        // Battery Saver
        val saver = SystemOptimizer.isPowerSaveMode(this)
        binding.valueSaver.setText(if (saver) R.string.saver_on else R.string.saver_off)
        setDot(binding.dotSaver, if (saver) R.color.green else R.color.yellow)
    }

    private fun setDot(view: View, colorRes: Int) {
        view.backgroundTintList =
            android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, colorRes))
    }

    private fun toast(res: Int) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** Target kecerahan saat hemat daya (0-255, sekitar 40%). */
        const val BRIGHTNESS_TARGET = 100

        /** Target timeout layar saat Ultra Mode: 30 detik. */
        const val TIMEOUT_TARGET_MS = 30_000
    }
}
