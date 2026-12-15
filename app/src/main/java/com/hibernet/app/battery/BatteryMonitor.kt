package com.hibernet.app.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.hibernet.app.R

/**
 * Modul pemantauan baterai HIBERNET.
 *
 * Membaca persentase, status charging, temperatur, tegangan, kesehatan, dan teknologi baterai
 * menggunakan API publik (ACTION_BATTERY_CHANGED + BatteryManager.BATTERY_PROPERTY_CAPACITY).
 *
 * CATATAN: statistik pemakaian daya per-aplikasi (BatteryStats) memerlukan izin sistem,
 * sehingga fitur "pantau penggunaan daya aplikasi sendiri" hanya berupa pengurangan kerja
 * background (tidak ada polling berlebihan, tidak ada wakelock, callback event-based).
 */
class BatteryMonitor(private val context: Context) {

    data class Snapshot(
        val percent: Int,
        val charging: Boolean,
        val temperatureC: Float?,
        val voltageMillivolt: Int?,
        val health: String,
        val technology: String
    )

    fun snapshot(): Snapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val sticky = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (t: Throwable) {
            null
        }

        var percent = -1
        var charging = false
        var temp: Float? = null
        var voltage: Int? = null
        var health = context.getString(R.string.health_unknown)
        var tech = ""

        if (sticky != null) {
            val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                percent = level * 100 / scale
            }
            val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val t = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            if (t != Int.MIN_VALUE) {
                temp = t / 10f
            }
            val v = sticky.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            if (v > 0) {
                voltage = v
            }
            health = mapHealth(sticky.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN))
            tech = sticky.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: ""
        }

        if (percent < 0 && bm != null) {
            try {
                val p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (p in 0..100) {
                    percent = p
                }
            } catch (t: Throwable) {
            }
        }

        return Snapshot(percent, charging, temp, voltage, health, tech)
    }

    fun percent(): Int = snapshot().percent

    private fun mapHealth(h: Int): String = when (h) {
        BatteryManager.BATTERY_HEALTH_GOOD -> context.getString(R.string.health_good)
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> context.getString(R.string.health_overheat)
        BatteryManager.BATTERY_HEALTH_DEAD -> context.getString(R.string.health_dead)
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> context.getString(R.string.health_over_voltage)
        BatteryManager.BATTERY_HEALTH_COLD -> context.getString(R.string.health_cold)
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> context.getString(R.string.health_failure)
        else -> context.getString(R.string.health_unknown)
    }

    companion object {
        fun isCharging(intent: Intent): Boolean {
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }

        fun percentFromIntent(intent: Intent): Int {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            return if (level >= 0 && scale > 0) level * 100 / scale else -1
        }
    }
}
