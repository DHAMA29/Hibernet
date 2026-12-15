# LAPORAN HASIL REVISI HIBERNET v1.1.0

Tanggal: Desember 2026

## 1. Ringkasan

Revisi fokus pada: optimasi baterai **tingkat perangkat** (bukan hanya aplikasi),
penyempurnaan Ultra Hotspot Mode, pengecilan ukuran APK, perbaikan kualitas, dan
pembuatan **APK release siap instal** yang benar-benar berhasil di-build.

## 2. Perubahan yang Dilakukan

### Fitur baru: Device Optimizer (optimasi tingkat perangkat)
- Halaman baru `Device Optimizer` (dibuka dari tombol "OPTIMASI SISTEM & BATERAI"
  di dashboard dan dari menu titik tiga).
- Kontrol nyata tanpa root:
  - **Sinkronisasi akun (auto-sync)** on/off seketika (`ContentResolver.setMasterSyncAutomatically`).
  - **Bluetooth** on/off di Android 10-11 (`BluetoothAdapter.disable/enable`, izin normal BLUETOOTH).
  - **Kecerahan + timeout layar** via `Settings.System` (butuh izin khusus "Modify system settings"
    yang diberikan pengguna satu kali; tombol pintas izin disediakan).
  - **Pengecualian battery optimization** untuk HIBERNET (dialog resmi Android).
  - Status **Battery Saver** + pintasan ke halamannya.
- Panduan Samsung One UI dengan pintasan ber-fallback (tidak pernah crash, selalu ada
  halaman cadangan): Power Saving Mode, Device Care > Baterai, Adaptive Battery,
  Background usage limits (Sleeping / Deep sleeping apps), Data Saver, Layar & kecerahan,
  Lokasi (GPS), NFC.

### Ultra Hotspot Mode disempurnakan
- **Langkah 5 aktivasi** kini menerapkan optimasi layar perangkat: kecerahan diturunkan
  ke ~40% dan timeout layar dipersingkat ke 30 detik (dapat dimatikan di Device Optimizer).
- **Deactivate** memulihkan SEMUA pengaturan yang diubah aplikasi lewat buku besar
  restore di Prefs: auto-sync, Bluetooth (bila HIBERNET yang mematikan), kecerahan,
  mode kecerahan (bila sebelumnya adaptive/otomatis), dan timeout layar.
- Pengaturan yang tidak dapat diubah otomatis (hotspot, mobile data, Battery Saver,
  NFC) tetap dilaporkan jujur sebagai tindakan pengguna dengan tombol ke Settings.

### Perbaikan kualitas & stabilitas
- Bug resource: style `Widget.Hibernet.StatusDot` diberi `parent=""` (sebelumnya aapt2
  mencari parent implisit `Widget.Hibernet` yang tidak ada - penyebab resource linking gagal).
- Bug layout: tag `com.google.android.material.radio.MaterialRadioButton` (package salah,
  tidak ada di material 1.12.0) diganti `RadioButton` bawaan yang di-tint otomatis M3.
- Bug kode: `snap.tech` -> `snap.technology`; `s(res, args)` -> `getString(res, args)`;
  selection radio pakai `RadioGroup.check()`; konstanta `Settings.Panel.ACTION_BATTERY_SAVER`
  dan `Settings.ACTION_DATA_SAVER_SETTINGS` tidak ada di API publik - diganti
  `ACTION_BATTERY_SAVER_SETTINGS` / action literal `android.settings.DATA_SAVER_SETTINGS`.
- History kini dimuat ulang setiap halaman dibuka (data selalu terbaru).
- Interval refresh Connection Monitor diturunkan 5 s -> 10 s (CPU/baterai lebih hemat).
- Manifest: izin `WRITE_SETTINGS` ditambahkan (dipagari `Settings.System.canWrite()`).

### Build & size
- Toolchain dinaikkan: **AGP 8.2.2 -> 8.4.2, Gradle 8.2 -> 8.7** (Gradle 8.2 tidak
  mendukung JDK 21; JDK 17-21 keduanya didukung).
- **R8 + resource shrinking aktif**, `resourceConfigurations("id")` (hanya terjemahan
  Indonesia dari library), metadata dependency `dependenciesInfo` dihapus.
- **Signing release dikonfigurasi permanen**: `keystore/hibernet-release.jks`
  (alias `hibernet`, password ada di `keystore/README-KEYSTORE.txt`).
- versionCode 2, versionName 1.1.0.

## 3. Optimasi Sistem yang Diterapkan (nyata, tanpa root)

| Optimasi | Cara | Status |
| --- | --- | --- |
| Auto-sync akun dimatikan saat Ultra Mode | API publik sync | Otomatis + pulih |
| Layar redup + cepat mati saat Ultra Mode | Settings.System + izin pengguna | Otomatis + pulih (perlu 1x beri izin) |
| Bluetooth mati saat Ultra Mode (Android 10-11) | BluetoothAdapter | Otomatis + pulih |
| Monitoring hemat CPU | Event-based callback, tanpa wakelock, ARP 60 s, notifikasi throttle 3 s | Berjalan |
| Layar cepat mati setelah aktivasi | Timeout 30 detik + instruksi tekan power | Otomatis |
| Power Saving Mode Samsung | Pintasan halaman resmi One UI + panduan | Manual (1 tap) |
| Adaptive Battery | Pintasan halaman Baterai One UI + panduan | Manual |
| Sleeping / Deep sleeping apps | Pintasan Background usage limits + panduan JANGAN matikan proses jaringan | Manual |
| Data Saver, Lokasi, NFC, AOD | Pintasan/panduan Settings resmi | Manual |

## 4. Fitur yang Benar-benar Berfungsi

- Monitoring mobile data / internet / hotspot (3 sinyal: ARP, heuristik sistem,
  konfirmasi pengguna) dan baterai (%, charging, suhu, tegangan, kesehatan).
- Aktivasi 7 langkah dengan status jujur (ACTIVE hanya setelah hotspot terkonfirmasi).
- Optimasi perangkat otomatis saat Ultra Mode + pemulihan persis saat berhenti.
- Notifikasi foreground dengan status real-time, tombol Nonaktifkan, peringatan
  baterai rendah sekali per ambang, dan pengingat setelah restart.
- Riwayat sesi (mulai/selesai, durasi, baterai awal-akhir, perangkat terbanyak) lokal.
- Device Optimizer penuh (kontrol + pintasan Samsung).
- Boot recovery: memulihkan konfigurasi, menjalankan monitoring, notifikasi pengingat.

## 5. Fitur yang Masih Butuh Interaksi Manual (batasan Android, dijujuri di UI)

- Mengaktifkan **hotspot** (aktivasi pertama & setelah restart) - 2 tap via Quick Settings
  atau tombol "Buka Pengaturan Hotspot".
- Mengaktifkan **mobile data** bila mati.
- Menyalakan **Battery Saver / Power Saving Mode Samsung**.
- Menambahkan aplikasi lain ke **Sleeping/Deep sleeping apps**.
- Mematikan **NFC** bila diinginkan.
- Memberi izin sekali: Modify system settings (optimasi layar), pengecualian battery
  optimization, notifikasi (Android 13+).

## 6. Ukuran APK Akhir

| | |
| --- | --- |
| **APK** | `HIBERNET-release.apk` |
| **Ukuran** | **2.13 MB** (target maksimal 5 MB - terpenuhi) |
| Sign | APK Signature Scheme v2, keystore `hibernet-release.jks` |
| versionCode / versionName | 2 / 1.1.0 |
| minSdk / targetSdk | 29 (Android 10) / 34 |

## 7. Status Build

- `gradle assembleRelease` - **BUILD SUCCESSFUL** (49 tasks), dengan R8 + shrinking.
- `apksigner verify` - **Verifies** (v2 scheme, 1 signer).
- `aapt2 dump badging` - package `com.hibernet.app`, minSdk 29, targetSdk 34, izin sesuai
  spesifikasi (10 izin, tanpa izin lokasi/kontak/pemindaian).
- QC statis (skrip `qc_hibernet.py`): **PASS** - semua referensi resource valid, XML valid,
  paket/kelas konsisten dengan folder.

## 8. Status Pengujian

- **Compile/build/sign/verify**: dilakukan penuh di lingkungan build ini - lulus.
- **Pengujian di perangkat fisik Samsung Android 10**: TIDAK dilakukan (sandbox tidak punya
  perangkat). Checklist pengujian 14 langkah tersedia di README.md bagian 7; instalasi
  sideload standar (Install unknown apps). Bila ada masalah saat instalasi/perilaku,
  laporkan dengan langkah checklist yang gagal.

## 9. Keterbatasan Android 10 Tanpa Root (jujur)

1. Tidak ada API publik untuk menyalakan hotspot/mobile data - harus manual (2 tap).
2. Hotspot tidak bisa menyala otomatis setelah restart; HIBERNET menampilkan notifikasi
   pengingat dan memulihkan status aplikasi.
3. Battery Saver dan Power Saving Mode Samsung tidak bisa dinyalakan otomatis.
4. NFC tidak bisa dimatikan programatik.
5. Android 12+ melarang pematikan Bluetooth programatik (di Android 10-11 tetap bisa).
6. Jumlah perangkat terhubung adalah deteksi best-effort via tabel ARP
   (berfungsi Android 10-11; di Android 12+ akses ARP dibatasi OS).
7. Aplikasi tidak dapat memaksa aplikasi lain masuk mode tidur - hanya panduan ke halaman
   resmi Samsung; proses sistem jaringan (data seluler & tethering) tidak pernah disentuh.
8. Tidak ada janji penghematan baterai dalam angka persentase tertentu - tergantung sinyal,
   perangkat, jumlah klien, dan pengaturan yang dipilih pengguna.

## 10. Cara Rebuild (untuk pengembangan lanjutan)

```bash
# CLI (JDK 17/21):
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk (sudah ter-sign)
```
Kredensial keystore ada di `keystore/README-KEYSTORE.txt`. Untuk update ke perangkat yang
sudah memasang APK ini, gunakan keystore yang sama.
