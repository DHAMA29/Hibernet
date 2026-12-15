package com.hibernet.app.hotspot

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.hibernet.app.data.Prefs
import java.io.File
import java.util.Locale

/**
 * Status hotspot hasil pemeriksaan best-effort.
 *
 * Android 10 tidak menyediakan API publik untuk membaca status tethering oleh aplikasi pihak ketiga.
 * HIBERNET memakai tiga sinyal berlapis (tanpa hidden API, tanpa root):
 * 1. CLIENTS_SEEN      - perangkat yang terhubung terdeteksi lewat tabel ARP (/proc/net/arp).
 * 2. USER_CONFIRMED    - pengguna menekan tombol "Sudah Aktif" pada dialog HIBERNET.
 * 3. SYSTEM_DETECTED   - heuristik: ada jaringan bertransport Wi-Fi tanpa kemampuan INTERNET
 *                        (profil khas jaringan AP lokal) terlihat oleh ConnectivityManager.
 */
data class HotspotState(
    val confirmed: Boolean,
    val source: Source,
    val clientCount: Int
) {
    enum class Source { CLIENTS_SEEN, USER_CONFIRMED, SYSTEM_DETECTED, NOT_CONFIRMED }
}

/**
 * Modul manajemen hotspot HIBERNET.
 *
 * Tanggung jawab:
 * - Memeriksa konektivitas dan menghitung perangkat terhubung (best-effort).
 * - Memantau indikasi status hotspot dengan metode yang diizinkan.
 * - Mengarahkan pengguna ke pengaturan tethering bila hotspot belum aktif.
 *
 * BATASAN RESMI ANDROID (ditaati modul ini):
 * - Aplikasi pihak ketiga TIDAK BISA mengaktifkan/mematikan tethering secara programatik.
 * - Oleh karena itu modul ini hanya MEMANTAU dan MENUNJUK JALAN, tidak pernah memaksa.
 */
class HotspotManager(private val context: Context) {

    data class Client(val ip: String, val mac: String, val iface: String)

    /** Baca tabel ARP. Berhasil di Android 10-11 untuk aplikasi target SDK 29.
     *  Bila dibaca di Android 12+ atau file dibatasi OS, method ini mengembalikan list kosong. */
    fun clients(): List<Client> {
        val result = mutableListOf<Client>()
        try {
            val file = File(ARP_FILE)
            if (file.exists()) {
                file.useLines { lines ->
                    lines.drop(1).forEach { line ->
                        val parts = line.trim().split(Regex("\\s+"))
                        if (parts.size >= 6) {
                            val ip = parts[0]
                            val mac = parts[3].uppercase(Locale.US)
                            val flags = parts[2].lowercase(Locale.US)
                            val iface = parts[5]
                            val macValid = mac.length == 17 && mac != "00:00:00:00:00:00"
                            val complete = flags == "0x2" || flags == "0x6"
                            if (macValid && complete && iface != "lo") {
                                result.add(Client(ip = ip, mac = mac, iface = iface))
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            // akses /proc/net/arp bisa dibatasi OS pada perangkat tertentu - bukan error fatal
        }
        return result.distinctBy { it.mac }
    }

    fun clientCount(): Int = clients().size

    /**
     * Pemeriksaan berlapis untuk mengonfirmasi hotspot aktif.
     * Juga memperbarui statistik sesi di Prefs (jumlah klien terbesar).
     */
    fun checkState(prefs: Prefs): HotspotState {
        val now = System.currentTimeMillis()
        val count = clientCount()

        if (count > 0) {
            prefs.lastClientSeenAt = now
            if (prefs.ultraModeActive && count > prefs.maxClientsThisSession) {
                prefs.maxClientsThisSession = count
            }
            return HotspotState(true, HotspotState.Source.CLIENTS_SEEN, count)
        }

        // Perangkat sempat terhubung baru-baru ini (ARP mengosongkan entri idle)
        val lastSeen = prefs.lastClientSeenAt
        if (lastSeen > 0 && now - lastSeen < CLIENT_MEMORY_MS) {
            return HotspotState(true, HotspotState.Source.CLIENTS_SEEN, 0)
        }

        if (prefs.hotspotConfirmedAt > 0) {
            return HotspotState(true, HotspotState.Source.USER_CONFIRMED, 0)
        }

        if (heuristicApActive()) {
            return HotspotState(true, HotspotState.Source.SYSTEM_DETECTED, 0)
        }

        return HotspotState(false, HotspotState.Source.NOT_CONFIRMED, 0)
    }

    /**
     * Heuristik: cari jaringan bertransport Wi-Fi yang TIDAK punya NET_CAPABILITY_INTERNET.
     * Jaringan klien Wi-Fi biasa selalu punya capability INTERNET, jadi tidak akan salah hitung.
     * Bukan API resmi tethering - hanya indikasi tambahan.
     */
    private fun heuristicApActive(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            cm.allNetworks.any { n ->
                val caps = cm.getNetworkCapabilities(n) ?: return@any false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE) &&
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            }
        } catch (t: Throwable) {
            false
        }
    }

    companion object {
        private const val ARP_FILE = "/proc/net/arp"
        private const val CLIENT_MEMORY_MS = 2 * 60 * 1000L
    }
}
