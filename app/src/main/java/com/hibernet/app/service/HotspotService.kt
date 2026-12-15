package com.hibernet.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hibernet.app.HibernetApp
import com.hibernet.app.MainActivity
import com.hibernet.app.R
import com.hibernet.app.battery.BatteryMonitor
import com.hibernet.app.data.Prefs
import com.hibernet.app.engine.UltraModeEngine
import com.hibernet.app.engine.UltraModeStatus
import com.hibernet.app.hotspot.HotspotManager

/**
 * Foreground service monitoring HIBERNET.
 *
 * Prinsip efisiensi (sesuai spesifikasi):
 * - TIDAK memakai wakelock.
 * - TIDAK mem-polling jaringan tiap detik: status jaringan didapat lewat callback
 *   ConnectivityManager.registerDefaultNetworkCallback (event-based), baterai lewat
 *   broadcast ACTION_BATTERY_CHANGED (event-based).
 * - Satu-satunya polling adalah pembacaan tabel ARP tiap 60 detik (operasi sangat murah)
 *   untuk menghitung perangkat terhubung, karena tidak ada event sistem untuk itu di Android 10.
 * - Notifikasi hanya diperbarui maksimal sekali per 3 detik (throttle).
 * - Pemadaman bersih di onDestroy: callback dan receiver dilepas, ticker dihentikan.
 */
class HotspotService : Service() {

    private lateinit var prefs: Prefs
    private lateinit var engine: UltraModeEngine
    private lateinit var batteryMonitor: BatteryMonitor
    private lateinit var hotspotManager: HotspotManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private var arpRunnable: Runnable? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var batteryReceiver: BroadcastReceiver? = null

    @Volatile
    private var lastNotifUpdateAt = 0L

    private val engineListener = object : UltraModeEngine.Listener {
        override fun onStepUpdate(step: Int, total: Int, title: String) {
            // service tidak menampilkan langkah aktivasi
        }

        override fun onStepResult(result: com.hibernet.app.engine.StepResult) {
            // service tidak menampilkan langkah aktivasi
        }

        override fun onStatusChanged(status: UltraModeStatus) {
            scheduleNotificationUpdate(0L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs.get(this)
        engine = UltraModeEngine.getInstance(this)
        batteryMonitor = BatteryMonitor(this)
        hotspotManager = HotspotManager(this)
        engine.addListener(engineListener)
        registerNetworkMonitoring()
        registerBatteryMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DEACTIVATE) {
            engine.deactivate()
            stopMonitor()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            // Type wajib dideklarasikan untuk targetSdk 34; di Android 10 nilai ini diabaikan framework
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        startArpTicker()
        return START_STICKY
    }

    override fun onDestroy() {
        engine.removeListener(engineListener)
        netCallback?.let { cb ->
            try {
                val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(cb)
            } catch (t: Throwable) {
            }
        }
        netCallback = null
        batteryReceiver?.let { br ->
            try {
                unregisterReceiver(br)
            } catch (t: Throwable) {
            }
        }
        batteryReceiver = null
        stopArpTicker()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    // ---------------------------------------------------------------- monitoring

    private fun registerNetworkMonitoring() {
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    engine.refreshStatus()
                    scheduleNotificationUpdate(1000L)
                }

                override fun onLost(network: Network) {
                    engine.refreshStatus()
                    scheduleNotificationUpdate(1000L)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    scheduleNotificationUpdate(1000L)
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        } catch (t: Throwable) {
            netCallback = null
        }
    }

    private fun registerBatteryMonitoring() {
        try {
            val br = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    handleBatteryChanged(intent)
                }
            }
            ContextCompat.registerReceiver(
                this, br, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            batteryReceiver = br
        } catch (t: Throwable) {
            batteryReceiver = null
        }
    }

    private fun handleBatteryChanged(intent: Intent) {
        val percent = BatteryMonitor.percentFromIntent(intent)
        val charging = BatteryMonitor.isCharging(intent)
        if (charging) {
            // reset penanda peringatan saat mulai mengisi daya
            if (prefs.lowBatteryWarnedLevel != -1) {
                prefs.lowBatteryWarnedLevel = -1
            }
            return
        }
        val threshold = prefs.batteryWarningLevel
        if (percent in 0..threshold && prefs.lowBatteryWarnedLevel == -1) {
            prefs.lowBatteryWarnedLevel = percent
            if (prefs.notificationsEnabled && areNotificationsGranted()) {
                showLowBatteryNotification(percent)
            }
        }
        scheduleNotificationUpdate(1000L)
    }

    private fun areNotificationsGranted(): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun startArpTicker() {
        stopArpTicker()
        val r = object : Runnable {
            override fun run() {
                if (!prefs.ultraModeActive) {
                    return
                }
                engine.refreshStatus()
                scheduleNotificationUpdate(0L)
                mainHandler.postDelayed(this, ARP_INTERVAL_MS)
            }
        }
        arpRunnable = r
        mainHandler.postDelayed(r, ARP_INTERVAL_MS)
    }

    private fun stopArpTicker() {
        arpRunnable?.let { mainHandler.removeCallbacks(it) }
        arpRunnable = null
    }

    private fun scheduleNotificationUpdate(delayMs: Long) {
        mainHandler.postDelayed({
            val now = SystemClock.elapsedRealtime()
            if (now - lastNotifUpdateAt >= MIN_UPDATE_INTERVAL_MS) {
                lastNotifUpdateAt = now
                try {
                    val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildNotification())
                } catch (t: Throwable) {
                }
            }
        }, delayMs)
    }

    private fun stopMonitor() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------------------------------------------------------------- notifikasi

    private fun buildNotification(): Notification {
        val snap = batteryMonitor.snapshot()
        val clients = try {
            hotspotManager.clientCount()
        } catch (t: Throwable) {
            -1
        }
        val clientsText = if (clients >= 0) clients.toString() else getString(R.string.value_unknown)

        val openApp = PendingIntent.getActivity(
            this, 1001,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val deactivate = PendingIntent.getService(
            this, 1002,
            Intent(this, HotspotService::class.java).setAction(ACTION_DEACTIVATE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, HibernetApp.CH_MONITOR)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(
                getString(
                    R.string.notif_monitor_content,
                    engine.status.label,
                    snap.percent,
                    clientsText
                )
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notif_action_deactivate), deactivate)
            .build()
    }

    private fun showLowBatteryNotification(percent: Int) {
        val openApp = PendingIntent.getActivity(
            this, 1003,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, HibernetApp.CH_ALERT)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(getString(R.string.notif_low_title, percent))
            .setContentText(getString(R.string.notif_low_text))
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(LOW_BATTERY_NOTIFICATION_ID, notif)
        } catch (t: Throwable) {
        }
    }

    companion object {
        const val ACTION_DEACTIVATE = "com.hibernet.app.action.DEACTIVATE"

        private const val NOTIFICATION_ID = 1001
        private const val LOW_BATTERY_NOTIFICATION_ID = 1002
        private const val ARP_INTERVAL_MS = 60_000L
        private const val MIN_UPDATE_INTERVAL_MS = 3_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, HotspotService::class.java)
            )
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, HotspotService::class.java))
            } catch (t: Throwable) {
            }
        }
    }
}
