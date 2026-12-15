package com.hibernet.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.hibernet.app.battery.BatteryMonitor
import com.hibernet.app.data.Prefs
import com.hibernet.app.engine.StepResult
import com.hibernet.app.engine.UltraModeEngine
import com.hibernet.app.engine.UltraModeStatus
import com.hibernet.app.history.HistoryActivity
import com.hibernet.app.hotspot.HotspotManager
import com.hibernet.app.hotspot.HotspotState
import com.hibernet.app.monitor.BatteryMonitorActivity
import com.hibernet.app.monitor.ConnectionMonitorActivity
import com.hibernet.app.settings.SettingsActivity
import com.hibernet.app.system.DeviceOptimizerActivity
import com.hibernet.app.util.Formatters
import com.hibernet.app.util.SettingsIntents
import com.hibernet.app.databinding.ActivityMainBinding

/**
 * Dashboard HIBERNET.
 * Menampilkan status Ultra Mode, mobile data, hotspot, baterai, perangkat terhubung,
 * dan durasi mode aktif, dengan satu tombol utama ACTIVATE / DEACTIVATE ULTRA MODE.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var engine: UltraModeEngine
    private lateinit var hotspotManager: HotspotManager
    private lateinit var batteryMonitor: BatteryMonitor

    private val uiHandler = Handler(Looper.getMainLooper())
    private var ticker: Runnable? = null
    private var tickCount = 0
    private var lastStatus: UltraModeStatus? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            renderBattery()
        }
    }

    private val engineListener = object : UltraModeEngine.Listener {
        override fun onStepUpdate(step: Int, total: Int, title: String) {
            binding.progressActivation.isVisible = true
            binding.textStep.isVisible = true
            binding.textStep.text = getString(R.string.step_progress, step, total, title)
        }

        override fun onStepResult(result: StepResult) {
            if (result.needsUserAction && result.blocking.not()) {
                appendIssue(result)
            }
        }

        override fun onStatusChanged(status: UltraModeStatus) {
            announceTransition(status)
            renderStatus()
            renderConnectivity()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs.get(this)
        engine = UltraModeEngine.getInstance(this)
        hotspotManager = HotspotManager(this)
        batteryMonitor = BatteryMonitor(this)

        setSupportActionBar(binding.toolbar)

        binding.btnActivate.setOnClickListener { onActivateClicked() }

        binding.btnStartReminder.setOnClickListener {
            prefs.startReminderDismissed = true
            binding.bannerReminder.isVisible = false
            onActivateClicked()
        }
        binding.btnDismissReminder.setOnClickListener {
            prefs.startReminderDismissed = true
            binding.bannerReminder.isVisible = false
        }

        binding.btnOpenHotspot.setOnClickListener { SettingsIntents.openTetherSettings(this) }
        binding.btnConfirmHotspot.setOnClickListener { engine.confirmHotspotManually() }
        binding.btnOpenData.setOnClickListener { SettingsIntents.openMobileDataSettings(this) }
        binding.btnOpenSaver.setOnClickListener { SettingsIntents.openBatterySaverPanel(this) }

        binding.cardData.setOnClickListener { open(ConnectionMonitorActivity::class.java) }
        binding.cardHotspot.setOnClickListener { open(ConnectionMonitorActivity::class.java) }
        binding.cardDevices.setOnClickListener { open(ConnectionMonitorActivity::class.java) }
        binding.cardBattery.setOnClickListener { open(BatteryMonitorActivity::class.java) }
        binding.cardDuration.setOnClickListener { open(HistoryActivity::class.java) }
        binding.btnOptimizer.setOnClickListener { open(DeviceOptimizerActivity::class.java) }

        engine.addListener(engineListener)
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        renderAll()
        startTicker()
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(batteryReceiver)
        } catch (t: Throwable) {
        }
        stopTicker()
    }

    override fun onDestroy() {
        engine.removeListener(engineListener)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- menu navigasi

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_connection -> {
                open(ConnectionMonitorActivity::class.java); true
            }
            R.id.action_battery -> {
                open(BatteryMonitorActivity::class.java); true
            }
            R.id.action_optimizer -> {
                open(DeviceOptimizerActivity::class.java); true
            }
            R.id.action_history -> {
                open(HistoryActivity::class.java); true
            }
            R.id.action_settings -> {
                open(SettingsActivity::class.java); true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun open(cls: Class<*>) {
        startActivity(Intent(this, cls))
    }

    // ---------------------------------------------------------------- aksi utama

    private fun onActivateClicked() {
        if (engine.status == UltraModeStatus.ACTIVATING) return
        binding.textIssues.text = ""
        binding.textIssues.isVisible = false
        if (prefs.ultraModeActive) {
            engine.deactivate()
        } else {
            ensureNotificationPermission()
            engine.activate()
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            prefs.notificationsEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS
            )
        }
    }

    private fun appendIssue(result: StepResult) {
        val current = binding.textIssues.text?.toString() ?: ""
        val line = "- ${result.message}"
        binding.textIssues.text = if (current.isEmpty()) line else "$current\n$line"
        binding.textIssues.isVisible = true
        // Tidak membuka Settings otomatis di sini: pengguna memutuskan lewat banner/tombol.
    }

    private fun announceTransition(status: UltraModeStatus) {
        val previous = lastStatus
        lastStatus = status
        when {
            status == UltraModeStatus.ACTIVE && previous != UltraModeStatus.ACTIVE ->
                android.widget.Toast.makeText(this, R.string.toast_activated, android.widget.Toast.LENGTH_SHORT).show()
            status == UltraModeStatus.READY && previous != null && previous != UltraModeStatus.READY ->
                android.widget.Toast.makeText(this, R.string.toast_deactivated, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------------------------------------------------------- render

    private fun renderAll() {
        renderStatus()
        renderConnectivity()
        renderBattery()
        renderDevices()
        renderDuration()
        renderReminder()
    }

    private fun renderStatus() {
        val status = engine.status
        val modeOn = prefs.ultraModeActive

        val (statusText, descRes) = when (status) {
            UltraModeStatus.READY -> getString(R.string.status_ready) to R.string.status_ready_desc
            UltraModeStatus.ACTIVATING -> getString(R.string.status_activating) to R.string.status_activating_desc
            UltraModeStatus.ACTIVE -> getString(R.string.status_active) to R.string.status_active_desc
            UltraModeStatus.PARTIALLY_ACTIVE -> getString(R.string.status_partially) to R.string.status_partial_desc
            UltraModeStatus.DISCONNECTED -> getString(R.string.status_disconnected) to R.string.status_disconnected_desc
            UltraModeStatus.ERROR -> getString(R.string.status_error) to R.string.status_error_desc
        }
        binding.textStatus.text = statusText
        binding.textStatusDesc.setText(descRes)

        val dotColor = when (status) {
            UltraModeStatus.ACTIVE -> R.color.green
            UltraModeStatus.READY -> R.color.text_secondary
            UltraModeStatus.ACTIVATING, UltraModeStatus.PARTIALLY_ACTIVE -> R.color.yellow
            else -> R.color.red
        }
        setDot(binding.dotStatus, dotColor)

        binding.btnActivate.isEnabled = status != UltraModeStatus.ACTIVATING
        binding.btnActivate.text = when {
            status == UltraModeStatus.ACTIVATING -> getString(R.string.btn_processing)
            modeOn -> getString(R.string.btn_deactivate)
            else -> getString(R.string.btn_activate)
        }
        val btnColor = if (modeOn) R.color.red else R.color.green
        binding.btnActivate.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(this, btnColor))
        binding.btnActivate.setTextColor(
            ContextCompat.getColor(this, if (modeOn) R.color.white else R.color.black)
        )

        binding.progressActivation.isVisible = status == UltraModeStatus.ACTIVATING
        binding.textStep.isVisible = status == UltraModeStatus.ACTIVATING

        // Banner mengikuti kondisi nyata (bukan hanya hasil langkah)
        val dataUp = engine.isMobileDataUp()
        val hotspotOk = hotspotManager.checkState(prefs).confirmed
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val saverOn = try {
            pm.isPowerSaveMode
        } catch (t: Throwable) {
            false
        }

        binding.bannerData.isVisible = modeOn && !dataUp
        binding.bannerHotspot.isVisible = modeOn && !hotspotOk && status != UltraModeStatus.ACTIVATING
        binding.bannerSaver.isVisible =
            modeOn && prefs.batterySaverGuidance && !saverOn && status != UltraModeStatus.ACTIVATING
    }

    private fun renderConnectivity() {
        val dataUp = engine.isMobileDataUp()
        binding.valueData.text = getString(if (dataUp) R.string.value_active else R.string.value_inactive)
        setDot(binding.dotData, if (dataUp) R.color.green else R.color.red)
        binding.subData.setText(if (engine.isInternetValidated()) R.string.sub_internet_ok else R.string.sub_internet_not_ok)

        val hs = hotspotManager.checkState(prefs)
        val hotspotText = when (hs.source) {
            HotspotState.Source.CLIENTS_SEEN ->
                getString(R.string.hotspot_active_clients, hs.clientCount)
            HotspotState.Source.SYSTEM_DETECTED -> getString(R.string.hotspot_detected)
            HotspotState.Source.USER_CONFIRMED -> getString(R.string.hotspot_confirmed)
            HotspotState.Source.NOT_CONFIRMED -> getString(R.string.hotspot_off)
        }
        binding.valueHotspot.text = hotspotText
        setDot(
            binding.dotHotspot,
            if (hs.confirmed) R.color.green else if (prefs.ultraModeActive) R.color.yellow else R.color.red
        )
        binding.subHotspot.setText(
            if (hs.confirmed) R.string.sub_hotspot_ok else R.string.sub_hotspot_unconfirmed
        )
    }

    private fun renderBattery() {
        val snap = batteryMonitor.snapshot()
        binding.valueBattery.text = Formatters.percent(snap.percent)
        binding.subBattery.setText(if (snap.charging) R.string.battery_charging else R.string.battery_discharging)
        val dotColor = when {
            snap.charging -> R.color.green
            snap.percent in 0..10 -> R.color.red
            snap.percent in 0..prefs.batteryWarningLevel -> R.color.yellow
            else -> R.color.green
        }
        setDot(binding.dotBattery, dotColor)
    }

    private fun renderDevices() {
        val count = hotspotManager.clientCount()
        val known = count >= 0
        binding.valueDevices.text = if (known) count.toString() else getString(R.string.value_unknown)
        binding.subDevices.setText(
            if (known) R.string.sub_devices_ok else R.string.sub_devices_unavailable
        )
        val dotColor = when {
            !known -> R.color.text_secondary
            count > 0 -> R.color.green
            prefs.ultraModeActive -> R.color.yellow
            else -> R.color.text_secondary
        }
        setDot(binding.dotDevices, dotColor)
    }

    private fun renderDuration() {
        val start = prefs.sessionStartAt
        binding.valueDuration.text =
            if (prefs.ultraModeActive && start > 0) Formatters.duration(System.currentTimeMillis() - start)
            else "00:00:00"
    }

    private fun renderReminder() {
        binding.bannerReminder.isVisible =
            prefs.startModeReminder && !prefs.ultraModeActive && !prefs.startReminderDismissed
    }

    private fun setDot(view: View, colorRes: Int) {
        view.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(this, colorRes))
    }

    // ---------------------------------------------------------------- ticker ringan (hanya saat UI terlihat)

    private fun startTicker() {
        stopTicker()
        val r = object : Runnable {
            override fun run() {
                tickCount++
                if (prefs.ultraModeActive) {
                    renderDuration()
                }
                if (tickCount % 5 == 0) {
                    renderConnectivity()
                    renderDevices()
                }
                uiHandler.postDelayed(this, 1000L)
            }
        }
        ticker = r
        uiHandler.postDelayed(r, 1000L)
    }

    private fun stopTicker() {
        ticker?.let { uiHandler.removeCallbacks(it) }
        ticker = null
    }

    companion object {
        private const val REQ_NOTIFICATIONS = 41
    }
}
