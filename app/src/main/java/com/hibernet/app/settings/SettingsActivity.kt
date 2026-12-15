package com.hibernet.app.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.hibernet.app.BuildConfig
import com.hibernet.app.R
import com.hibernet.app.data.HistoryStore
import com.hibernet.app.data.Prefs
import com.hibernet.app.databinding.ActivitySettingsBinding
import com.hibernet.app.engine.UltraModeEngine
import com.hibernet.app.service.HotspotService
import com.hibernet.app.util.SettingsIntents

/**
 * Halaman pengaturan HIBERNET. Semua perubahan langsung disimpan ke SharedPreferences.
 * Toggle Connection Monitoring langsung menjalankan/menghentikan service bila Ultra Mode aktif.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: Prefs
    private lateinit var engine: UltraModeEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs.get(this)
        engine = UltraModeEngine.getInstance(this)

        binding.toolbar.setNavigationOnClickListener { finish() }

        bindSwitch(binding.swAutoRecovery, { prefs.autoRecovery }, { prefs.autoRecovery = it })
        bindSwitch(binding.swSaverGuidance, { prefs.batterySaverGuidance }, { prefs.batterySaverGuidance = it })
        bindSwitch(binding.swBluetooth, { prefs.autoDisableBluetooth }, { prefs.autoDisableBluetooth = it })
        bindSwitch(binding.swSync, { prefs.autoDisableSync }, { prefs.autoDisableSync = it })
        bindSwitch(binding.swStartReminder, { prefs.startModeReminder }, { prefs.startModeReminder = it })

        binding.swNotifications.isChecked = prefs.notificationsEnabled
        binding.swNotifications.setOnCheckedChangeListener { _, checked ->
            prefs.notificationsEnabled = checked
            if (checked && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS
                )
            }
        }

        binding.swMonitoring.isChecked = prefs.connectionMonitoring
        binding.swMonitoring.setOnCheckedChangeListener { _, checked ->
            prefs.connectionMonitoring = checked
            if (prefs.ultraModeActive) {
                if (checked) {
                    try {
                        HotspotService.start(this)
                    } catch (t: Throwable) {
                    }
                } else {
                    HotspotService.stop(this)
                }
            }
        }

        // Ambang peringatan baterai: 30 / 20 / 10
        when (prefs.batteryWarningLevel) {
            30 -> binding.radioGroupThreshold.check(R.id.radio30)
            10 -> binding.radioGroupThreshold.check(R.id.radio10)
            else -> binding.radioGroupThreshold.check(R.id.radio20)
        }
        binding.radioGroupThreshold.setOnCheckedChangeListener { _, checkedId ->
            prefs.batteryWarningLevel = when (checkedId) {
                R.id.radio30 -> 30
                R.id.radio10 -> 10
                else -> 20
            }
        }

        binding.btnBattOpt.setOnClickListener {
            if (engine.isIgnoringBatteryOptimizations()) {
                Toast.makeText(this, R.string.batt_opt_already, Toast.LENGTH_SHORT).show()
            } else {
                SettingsIntents.requestIgnoreBatteryOptimizations(this)
            }
        }
        binding.btnNotificationSettings.setOnClickListener {
            SettingsIntents.openAppNotificationSettings(this)
        }
        binding.btnClearHistory.setOnClickListener { confirmClearHistory() }
        binding.btnAbout.setOnClickListener { showAbout() }

        binding.textVersion.text = getString(R.string.version_label, BuildConfig.VERSION_NAME)
    }

    override fun onResume() {
        super.onResume()
        refreshBatteryOptimization()
    }

    private fun refreshBatteryOptimization() {
        val ignored = engine.isIgnoringBatteryOptimizations()
        binding.textBattOptStatus.setText(
            if (ignored) R.string.batt_opt_status_ok else R.string.batt_opt_status_no
        )
        binding.textBattOptStatus.setTextColor(
            ContextCompat.getColor(this, if (ignored) R.color.green else R.color.yellow)
        )
        binding.btnBattOpt.isVisible = true
    }

    private fun bindSwitch(
        switch: MaterialSwitch,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit
    ) {
        switch.isChecked = getter()
        switch.setOnCheckedChangeListener { _, checked -> setter(checked) }
    }

    private fun confirmClearHistory() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_clear_title)
            .setMessage(R.string.dialog_clear_text)
            .setPositiveButton(R.string.dialog_positive) { _, _ ->
                HistoryStore.clear(this)
                Toast.makeText(this, R.string.cleared_toast, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.dialog_negative, null)
            .show()
    }

    private fun showAbout() {
        val message = getString(
            R.string.about_message,
            BuildConfig.VERSION_NAME
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.about_title)
            .setMessage(message)
            .setPositiveButton(R.string.dialog_positive, null)
            .show()
    }

    companion object {
        private const val REQ_NOTIFICATIONS = 43
    }
}
