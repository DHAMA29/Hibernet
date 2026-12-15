package com.hibernet.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.hibernet.app.data.Prefs

/**
 * Application class HIBERNET.
 * Tugasnya ringan: menyiapkan SharedPreferences dan notification channel.
 */
class HibernetApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Prefs.get(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        val monitor = NotificationChannel(
            CH_MONITOR,
            getString(R.string.channel_monitor),
            NotificationManager.IMPORTANCE_LOW
        )
        monitor.description = getString(R.string.channel_monitor_desc)

        val alerts = NotificationChannel(
            CH_ALERT,
            getString(R.string.channel_alert),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        alerts.description = getString(R.string.channel_alert_desc)

        nm.createNotificationChannel(monitor)
        nm.createNotificationChannel(alerts)
    }

    companion object {
        const val CH_MONITOR = "hibernet_monitor"
        const val CH_ALERT = "hibernet_alert"
    }
}
