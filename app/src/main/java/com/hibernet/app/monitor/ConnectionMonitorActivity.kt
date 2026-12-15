package com.hibernet.app.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.hibernet.app.R
import com.hibernet.app.data.Prefs
import com.hibernet.app.databinding.ActivityConnectionMonitorBinding
import com.hibernet.app.engine.UltraModeEngine
import com.hibernet.app.hotspot.HotspotManager
import com.hibernet.app.hotspot.HotspotState
import com.hibernet.app.util.SettingsIntents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Connection Monitor: status mobile data, internet, jaringan aktif,
 * kondisi hotspot, dan daftar perangkat yang terdeteksi di tabel ARP.
 */
class ConnectionMonitorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityConnectionMonitorBinding
    private lateinit var prefs: Prefs
    private lateinit var engine: UltraModeEngine
    private lateinit var hotspotManager: HotspotManager

    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var refreshRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityConnectionMonitorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs.get(this)
        engine = UltraModeEngine.getInstance(this)
        hotspotManager = HotspotManager(this)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnRefresh.setOnClickListener { render() }
        binding.btnOpenHotspot.setOnClickListener { SettingsIntents.openTetherSettings(this) }
        binding.btnOpenInternetPanel.setOnClickListener { SettingsIntents.openInternetPanel(this) }
    }

    override fun onResume() {
        super.onResume()
        registerNetworkCallback()
        startRefreshLoop()
        render()
    }

    override fun onPause() {
        super.onPause()
        unregisterNetworkCallback()
        stopRefreshLoop()
    }

    private fun registerNetworkCallback() {
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnUiThread { render() }
                }

                override fun onLost(network: Network) {
                    runOnUiThread { render() }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    runOnUiThread { render() }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        } catch (t: Throwable) {
            netCallback = null
        }
    }

    private fun unregisterNetworkCallback() {
        netCallback?.let { cb ->
            try {
                (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(cb)
            } catch (t: Throwable) {
            }
        }
        netCallback = null
    }

    private fun startRefreshLoop() {
        stopRefreshLoop()
        val r = object : Runnable {
            override fun run() {
                render()
                // 10 detik: cukup responsif tanpa membakar CPU/baterai
                uiHandler.postDelayed(this, REFRESH_INTERVAL_MS)
            }
        }
        refreshRunnable = r
        uiHandler.postDelayed(r, REFRESH_INTERVAL_MS)
    }

    private fun stopRefreshLoop() {
        refreshRunnable?.let { uiHandler.removeCallbacks(it) }
        refreshRunnable = null
    }

    private fun render() {
        // ---- Mobile data ----
        val dataUp = engine.isMobileDataUp()
        val dataStateText = try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            when (tm?.dataState) {
                TelephonyManager.DATA_CONNECTED -> getString(R.string.data_state_connected)
                TelephonyManager.DATA_CONNECTING -> getString(R.string.data_state_connecting)
                TelephonyManager.DATA_SUSPENDED -> getString(R.string.data_state_suspended)
                else -> getString(R.string.data_state_disconnected)
            }
        } catch (t: Throwable) {
            getString(R.string.data_state_disconnected)
        }
        binding.valueMobileData.setText(
            if (dataUp) R.string.value_active else R.string.value_inactive
        )
        binding.subMobileData.text = getString(R.string.sub_data_state, dataStateText)
        setDot(binding.dotMobileData, if (dataUp) R.color.green else R.color.red)

        // ---- Internet ----
        val validated = engine.isInternetValidated()
        binding.valueInternet.setText(if (validated) R.string.internet_validated else R.string.internet_not_validated)
        setDot(binding.dotInternet, if (validated) R.color.green else R.color.yellow)

        // ---- Jaringan aktif ----
        val (typeText, metered) = activeNetworkInfo()
        binding.valueNetwork.text = typeText
        binding.subNetwork.setText(
            if (metered) R.string.network_metered else R.string.network_not_metered
        )

        // ---- Hotspot ----
        val hs = hotspotManager.checkState(prefs)
        binding.valueHotspotStatus.setText(
            if (hs.confirmed) R.string.value_active else R.string.value_inactive
        )
        val sourceText = when (hs.source) {
            HotspotState.Source.CLIENTS_SEEN -> getString(R.string.hotspot_source_clients, hs.clientCount)
            HotspotState.Source.SYSTEM_DETECTED -> getString(R.string.hotspot_source_system)
            HotspotState.Source.USER_CONFIRMED -> getString(R.string.hotspot_source_user)
            HotspotState.Source.NOT_CONFIRMED -> getString(R.string.hotspot_source_none)
        }
        binding.subHotspotStatus.text = sourceText
        setDot(
            binding.dotHotspotStatus,
            if (hs.confirmed) R.color.green
            else if (prefs.ultraModeActive) R.color.yellow else R.color.red
        )

        // ---- Perangkat terdeteksi ----
        val clients = hotspotManager.clients()
        binding.valueClientCount.text =
            if (clients.isEmpty()) getString(R.string.clients_none)
            else getString(R.string.clients_count, clients.size)
        binding.textClients.text =
            if (clients.isEmpty()) getString(R.string.clients_empty_hint)
            else clients.joinToString("\n") { "${it.ip}   ${it.mac}   (${it.iface})" }

        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        binding.textLastUpdate.text = getString(R.string.last_update, sdf.format(Date()))
    }

    private fun activeNetworkInfo(): Pair<String, Boolean> {
        return try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val active = cm.activeNetwork
                ?: return getString(R.string.network_none) to false
            val caps = cm.getNetworkCapabilities(active)
                ?: return getString(R.string.network_none) to false
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> getString(R.string.network_cellular)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> getString(R.string.network_wifi)
                else -> getString(R.string.network_other)
            }
            type to cm.isActiveNetworkMetered
        } catch (t: Throwable) {
            getString(R.string.network_none) to false
        }
    }

    private fun setDot(view: View, colorRes: Int) {
        view.backgroundTintList =
            android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, colorRes))
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 10_000L
    }
}
