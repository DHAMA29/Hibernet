KEYSTORE RELEASE HIBERNET
=========================

File      : hibernet-release.jks
Alias     : hibernet
Password  : Hibernet2026Key  (sama untuk store dan key)
Algoritma : RSA 2048, SHA384withRSA, validitas 10.000 hari
DN        : CN=HIBERNET, OU=Mobile, O=HIBERNET, L=Jakarta, C=ID

PENTING
-------
1. Simpan file ini dengan aman. APK release yang kalian terima (HIBERNET-release.apk)
   ditandatangani dengan keystore ini (sertifikat SHA-256:
   1e0f9ed14730dad7ff86efc0d4340922d4eda87ad7a520b3897aafb59952de1d).
2. Untuk memasang PEMBARUAN (update) di atas versi yang sudah terpasang, APK baru HARUS
   ditandatangani dengan keystore YANG SAMA. Kehilangan keystore = harus uninstall dulu.
3. Untuk keamanan jangka panjang, ganti keystore milik sendiri:
   - Buat keystore baru:
     keytool -genkeypair -v -keystore hibernet-release.jks -alias hibernet \
       -keyalg RSA -keysize 2048 -validity 10000
   - Ubah password/alias di signingConfigs.release (app/build.gradle).
   - Uninstall APK lama, pasang APK baru hasil keystore baru.
