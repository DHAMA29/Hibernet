# HIBERNET

**Ultra Hotspot & Maximum Battery Efficiency Application** - v1.1.0

HIBERNET adalah aplikasi Android native (Kotlin) yang mengubah smartphone menjadi perangkat
hotspot khusus: fokus pada penerimaan **Mobile Data** dan pembagian koneksi melalui
**Wi-Fi Hotspot**, dengan aktivitas aplikasi dan **konsumsi daya perangkat** serendah mungkin.

- Min SDK: **Android 10 (API 29)** - target pertama: Samsung Galaxy Android 10
- Target SDK: 34 (tetap kompatibel Android 10; semua API baru dipagari pengecekan versi)
- Tanpa root, tanpa hidden API, tanpa Accessibility Service - hanya kemampuan resmi Android
- UI: XML layout + Material Components, tema gelap permanen (hitam / abu-abu gelap / hijau)
- Penyimpanan: SharedPreferences + file JSON lokal (riwayat). **Tidak ada data yang dikirim ke server.**
- APK release hasil build: **±2,1 MB** (R8 + resource shrinking aktif)

---

## 1. Konsep Mode

| Mode | Perilaku |
| --- | --- |
| NORMAL MODE | Smartphone dipakai seperti biasa; dashboard menampilkan status `READY`. |
| ULTRA HOTSPOT MODE | Aplikasi menjalankan 7 langkah aktivasi (termasuk optimasi layar/sinkronisasi perangkat), memantau koneksi/baterai event-based, dan mencatat sesi. |

Status Ultra Mode: `READY`, `ACTIVATING`, `ACTIVE`, `PARTIALLY ACTIVE`, `DISCONNECTED`, `ERROR`.
**ACTIVE hanya ditampilkan setelah koneksi hotspot terkonfirmasi** (perangkat terdeteksi,
terdeteksi heuristik sistem, atau konfirmasi pengguna). Indikator: hijau = aktif/terhubung,
merah = mati/terputus, kuning = perlu perhatian.

## 2. Kemampuan vs Batasan Android (jujur)

| Aksi | Kemampuan HIBERNET |
| --- | --- |
| Memantau mobile data, internet, baterai | Otomatis (API publik, event-based) |
| Mematikan sinkronisasi akun saat Ultra Mode | Otomatis (`WRITE_SYNC_SETTINGS`), dipulihkan saat Deactivate |
| Mematikan Bluetooth saat Ultra Mode | Otomatis di Android 10-11; di Android 12+ Android melarang aplikasi melakukannya, jadi hanya panduan manual |
| **Redupkan layar + persingkat timeout saat Ultra Mode** | Otomatis bila izin **Modify system settings** diberikan (`Settings.System`), nilai asli dipulihkan persis saat Deactivate |
| **Device Optimizer** (halaman baru) | Kontrol langsung: auto-sync, Bluetooth, kecerahan/timeout, pengecualian battery optimization |
| Integrasi Samsung One UI | Pintasan ber-fallback ke Power Saving Mode, Device Care/Baterai, Adaptive Battery, Sleeping/Deep sleeping apps, Data Saver, Lokasi, NFC + instruksi singkat |
| Menyalakan Battery Saver | Tidak bisa otomatis - aplikasi membuka halaman resmi `Settings.ACTION_BATTERY_SAVER_SETTINGS` |
| Menyalakan mobile data / hotspot / NFC | Tidak bisa otomatis (dilarang Android tanpa root) - aplikasi menampilkan tombol menuju Settings/Quick Settings |
| Menghitung perangkat terhubung | Best-effort lewat tabel ARP `/proc/net/arp` (berfungsi di Android 10-11 untuk target SDK 29) |
| Hotspot menyala otomatis setelah restart | Tidak mungkin tanpa root - BootReceiver hanya memulihkan status + menampilkan notifikasi pengingat |

Aplikasi **tidak pernah** mematikan hotspot otomatis, tidak menjanjikan penghematan baterai
dalam angka persentase tertentu, tidak pernah menyentuh proses sistem jaringan (data seluler
dan tethering), dan saat Emergency Exit **hanya memulihkan pengaturan yang diubah oleh
aplikasi** (bukan pengaturan pribadi pengguna).

## 3. Struktur Folder

```
HIBERNET/
├── settings.gradle
├── build.gradle                     # AGP 8.4.2, Kotlin 1.9.22
├── gradle.properties
├── gradlew / gradlew.bat            # wrapper scripts
├── gradle/wrapper/                  # gradle-wrapper.properties (Gradle 8.7)
├── keystore/hibernet-release.jks    # keystore release (lihat keystore/README-KEYSTORE.txt)
└── app/
    ├── build.gradle                 # minSdk 29, targetSdk 34, R8, signing release
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/hibernet/app/
        │   ├── HibernetApp.kt              # Application + notification channel
        │   ├── MainActivity.kt             # Dashboard + tombol ACTIVATE/DEACTIVATE
        │   ├── engine/
        │   │   ├── UltraModeEngine.kt      # 7 langkah aktivasi + optimasi perangkat + deactivate + boot restore
        │   │   ├── UltraModeStatus.kt      # enum status
        │   │   └── StepResult.kt           # model hasil langkah
        │   ├── hotspot/HotspotManager.kt   # ARP clients + heuristik AP
        │   ├── battery/BatteryMonitor.kt   # %, charging, temperatur, tegangan, kesehatan
        │   ├── service/HotspotService.kt   # Foreground Service monitoring (event-based)
        │   ├── receiver/BootReceiver.kt    # Auto recovery setelah restart
        │   ├── system/                     # *** BARU v1.1.0 ***
        │   │   ├── SystemOptimizer.kt      # kontrol daya tingkat perangkat (sync/BT/layar) + pintasan Samsung
        │   │   └── DeviceOptimizerActivity.kt  # halaman Device Optimizer
        │   ├── data/                       # Prefs (termasuk buku besar restore layar), HistoryStore, SessionRecord
        │   ├── monitor/                    # ConnectionMonitorActivity, BatteryMonitorActivity
        │   ├── history/                    # HistoryActivity + adapter
        │   ├── settings/SettingsActivity.kt
        │   └── util/                       # SettingsIntents, Formatters
        └── res/
            ├── layout/                     # 7 halaman (termasuk activity_device_optimizer.xml) + item riwayat
            ├── values/                     # colors, themes, strings (id)
            ├── drawable/                   # ikon vektor + dot_status
            ├── menu/menu_main.xml
            └── mipmap-anydpi-v26/          # adaptive launcher icon
```

## 4. Persyaratan Build

- Android Studio Iguana (2023.2.1) atau lebih baru (AGP 8.4 memerlukan Studio modern), atau
- CLI: **JDK 17 atau 21** + **Gradle 8.7** (wrapper dikonfigurasi ke 8.7)
- Koneksi internet untuk mengunduh dependency Gradle (pertama kali)

## 5. Build APK

**Melalui Android Studio (disarankan):**
1. `File > Open` lalu pilih folder `HIBERNET`.
2. Tunggu Gradle Sync selesai.
3. `Build > Build Bundle(s)/APK(s) > Build APK(s)` - release sudah otomatis ditandatangani
   dengan `keystore/hibernet-release.jks`.

**Melalui CLI:**

```bash
./gradlew assembleDebug          # APK debug  -> app/build/outputs/apk/debug/
./gradlew assembleRelease        # APK release ter-sign -> app/build/outputs/apk/release/
```

Keystore release sudah disertakan di `keystore/hibernet-release.jks`
(alias `hibernet`, password ada di `keystore/README-KEYSTORE.txt`). Jika ingin
mengganti dengan keystore sendiri, ganti `signingConfigs.release` di `app/build.gradle`.

## 6. Instalasi di Samsung Galaxy Android 10

1. Salin `HIBERNET-release.apk` ke HP (USB / drive / unduhan).
2. Di HP: **Settings > Biometrics and security > Install unknown apps** - izinkan sumber
   (mis. My Files) untuk memasang APK.
3. Pasang APK, buka HIBERNET.
4. (Sekali saja) Buka **Device Optimizer** > bagian Layar > **Beri Izin Modify System
   Settings** agar optimasi layar otomatis bisa dijalankan saat Ultra Mode.
5. (Disarankan) Di Device Optimizer: minta **Pengecualian Battery Optimization** dan nyalakan
   **Power Saving Mode Samsung** lewat pintasan yang disediakan.
6. Tekan **ACTIVATE ULTRA MODE**. Ikuti banner yang muncul:
   - Jika mobile data mati -> tombol "Buka Pengaturan Data".
   - Jika hotspot mati -> tombol "Buka Pengaturan Hotspot" (halaman Tethering), nyalakan
     hotspot, lalu tekan "Sudah Aktif".
7. Matikan layar (tekan tombol power) - monitoring tetap berjalan.
8. Saat selesai, tekan **DEACTIVATE ULTRA MODE**. Sinkronisasi, Bluetooth, kecerahan, dan
   timeout layar yang diubah aplikasi dipulihkan otomatis.

## 7. Pengujian di Samsung Android 10 (checklist QC)

1. **Build** - `assembleRelease` sukses tanpa error Kotlin/R8 (diverifikasi saat revisi ini).
2. **Halaman** - buka menu titik tiga: Connection Monitor, Battery Monitor, Device Optimizer,
   History, Settings; semua halaman terbuka dan tombol kembali berfungsi.
3. **Aktivasi** - tekan ACTIVATE; progres 7 langkah tampil; status tidak pernah `ACTIVE`
   sebelum hotspot terkonfirmasi (harusnya `PARTIALLY ACTIVE`).
4. **Optimasi layar** - beri izin Modify system settings; aktifkan Ultra Mode: kecerahan
   turun ke ~40% dan timeout jadi 30 detik; nonaktifkan: kembali persis seperti semula.
5. **Auto-sync** - saat aktif, auto-sync mati (cek Settings > Accounts); saat nonaktif, pulih.
6. **Bluetooth** - saat aktif, Bluetooth mati (Android 10); saat nonaktif, menyala kembali
   hanya jika HIBERNET yang mematikannya.
7. **Deaktivasi** - tekan DEACTIVATE; status kembali `READY`, notifikasi hilang.
8. **CPU rendah** - monitoring event-based; satu-satunya polling adalah baca tabel ARP tiap
   60 detik dan update notifikasi dibatasi 1x/3 detik. Tidak ada wakelock.
9. **Hotspot mati** - matikan hotspot saat mode aktif: status turun ke `PARTIALLY ACTIVE`
   dan banner kuning muncul; aplikasi tidak crash.
10. **Data mati** - matikan mobile data: status `DISCONNECTED`, banner merah muncul.
11. **Restart** - aktifkan Ultra Mode, restart HP: notifikasi pengingat muncul, status
    dipulihkan di dashboard (hotspot tetap harus dinyalakan manual - batasan Samsung/Android).
12. **Baterai rendah** - setel ambang 30/20/10 di Settings; saat persentase menyentuh ambang,
    notifikasi peringatan muncul sekali per sesi.
13. **Riwayat** - setelah beberapa sesi, halaman History menampilkan waktu mulai/selesai,
    durasi, baterai awal/akhir, dan perangkat terbanyak; "Hapus Riwayat" berfungsi.
14. **Pintasan Samsung** - buka Device Optimizer dan uji semua tombol "Buka": minimal harus
    membuka halaman fallback (Settings umum) tanpa crash.

## 8. Catatan Teknis Efisiensi

- `HotspotService` adalah foreground service `specialUse` (tipe dideklarasikan untuk
  Android 14+, diabaikan framework Android 10), `START_STICKY`, tanpa wakelock.
- Jaringan dipantau lewat `ConnectivityManager.registerDefaultNetworkCallback`;
  baterai lewat broadcast `ACTION_BATTERY_CHANGED` - keduanya event-based.
- UI dashboard hanya menghitung durasi tiap detik **saat terlihat**, dan membaca ulang
  status koneksi tiap 10 detik - berhenti penuh saat `onPause`.
- Connection Monitor membaca ulang tiap 10 detik (revisi: sebelumnya 5 detik).
- Tidak ada penggunaan lokasi, tidak ada scanning Wi-Fi, tidak ada API tersembunyi.
- Ukuran APK ditekan lewat R8 full-mode, `shrinkResources`, `resourceConfigurations("id")`,
  ikon/animasi vektor tanpa PNG, tanpa metadata dependency, tanpa library tambahan.

## 9. Privasi

Riwayat sesi dan konfigurasi disimpan hanya di penyimpanan internal aplikasi
(`filesDir/hibernet_history.json` + SharedPreferences). Tidak ada jaringan keluar ke server
eksternal, tidak ada analitik, tidak ada iklan.

## 10. Catatan Publikasi (opsional)

Permintaan pengecualian battery optimization (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) adalah
opsional dan diinisiasi pengguna. Jika ingin mempublikasi di Google Play, baca kebijakan
Play terkait penggunaan izin tersebut; untuk penggunaan pribadi/sideload tidak ada kendala.
