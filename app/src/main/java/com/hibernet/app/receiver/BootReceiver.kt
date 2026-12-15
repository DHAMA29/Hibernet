package com.hibernet.app.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hibernet.app.HibernetApp
import com.hibernet.app.MainActivity
import com.hibernet.app.R
import com.hibernet.app.data.Prefs
import com.hibernet.app.engine.UltraModeEngine
import com.hibernet.app.service.HotspotService

/**
 * BootReceiver HIBERNET (Auto Recovery).
 *
 * Ketika perangkat restart:
 * 1. Periksa apakah Ultra Mode sebelumnya aktif.
 * 2. Jika aktif dan Auto Recovery menyala: pulihkan konfigurasi aplikasi, jalankan monitoring,
 *    dan tampilkan notifikasi pengingat.
 * 3. Jika Auto Recovery mati: akhiri sesi dengan rapi.
 *
 * KETERBATASAN RESMI (jujur): aplikasi pihak ketiga TIDAK BISA mengaktifkan hotspot otomatis
 * setelah restart. Jadi notifikasi mengarahkan pengguna untuk mengaktifkan hotspot secara manual.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val appContext = context.applicationContext
        val prefs = Prefs.get(appContext)
        if (!prefs.ultraModeActive) return

        val engine = UltraModeEngine.getInstance(appContext)
        if (!prefs.autoRecovery) {
            engine.endSessionAfterBoot()
            return
        }

        engine.onBootRestore()

        if (prefs.connectionMonitoring) {
            try {
                HotspotService.start(appContext)
            } catch (t: Throwable) {
                // Android 12+ membatasi start FGS dari background - fallback notifikasi
                notifyFallback(appContext)
            }
        }
        notifyBootReminder(appContext)
    }

    private fun areNotificationsGranted(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun notifyBootReminder(context: Context) {
        if (!areNotificationsGranted(context)) return
        val openApp = PendingIntent.getActivity(
            context, 2001,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openSettings = PendingIntent.getActivity(
            context, 2002,
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, HibernetApp.CH_ALERT)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(context.getString(R.string.notif_boot_title))
            .setContentText(context.getString(R.string.notif_boot_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.notif_boot_text))
            )
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .addAction(0, context.getString(R.string.notif_boot_action_settings), openSettings)
            .build()
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(BOOT_NOTIFICATION_ID, notif)
        } catch (t: Throwable) {
        }
    }

    private fun notifyFallback(context: Context) {
        if (!areNotificationsGranted(context)) return
        val openApp = PendingIntent.getActivity(
            context, 2003,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, HibernetApp.CH_ALERT)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(context.getString(R.string.notif_fallback_title))
            .setContentText(context.getString(R.string.notif_fallback_text))
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(FALLBACK_NOTIFICATION_ID, notif)
        } catch (t: Throwable) {
        }
    }

    companion object {
        private const val BOOT_NOTIFICATION_ID = 2001
        private const val FALLBACK_NOTIFICATION_ID = 2002
    }
}
