package com.hibernet.app.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.hibernet.app.R
import com.hibernet.app.battery.BatteryMonitor
import com.hibernet.app.data.Prefs
import com.hibernet.app.databinding.ActivityBatteryMonitorBinding
import com.hibernet.app.util.Formatters
import com.hibernet.app.util.SettingsIntents

/**
 * Battery Monitor: persentase, status pengisian, temperatur, tegangan,
 * kesehatan, teknologi, status Battery Saver, dan ambang peringatan.
 */
class BatteryMonitorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBatteryMonitorBinding
    private lateinit var prefs: Prefs
    private lateinit var batteryMonitor: BatteryMonitor

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBatteryMonitorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs.get(this)
        batteryMonitor = BatteryMonitor(this)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnOpenSaver.setOnClickListener { SettingsIntents.openBatterySaverPanel(this) }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        render()
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(batteryReceiver)
        } catch (t: Throwable) {
        }
    }

    private fun render() {
        val snap = batteryMonitor.snapshot()

        binding.textBatteryBig.text = Formatters.percent(snap.percent)
        binding.textBatteryState.setText(
            if (snap.charging) R.string.battery_charging else R.string.battery_discharging
        )

        binding.textTemperature.text = Formatters.temperature(snap.temperatureC)
        binding.textVoltage.text = Formatters.voltage(snap.voltageMillivolt)
        binding.textHealth.text = snap.health
        binding.textTechnology.text = snap.technology.ifEmpty { getString(R.string.value_unknown) }

        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val saverOn = try {
            pm.isPowerSaveMode
        } catch (t: Throwable) {
            false
        }
        binding.textSaverStatus.setText(if (saverOn) R.string.saver_on else R.string.saver_off)
        binding.textSaverStatus.setTextColor(
            ContextCompat.getColor(this, if (saverOn) R.color.green else R.color.text_secondary)
        )

        binding.textThreshold.text = getString(R.string.threshold_label, prefs.batteryWarningLevel)

        val low = !snap.charging && snap.percent in 0..prefs.batteryWarningLevel
        binding.bannerLow.isVisible = low
    }

    private fun setDot(view: View, colorRes: Int) {
        view.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(this, colorRes))
    }
}
