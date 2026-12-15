# HIBERNET - aturan R8/ProGuard
# Tidak ada refleksi khusus; semua API dipanggil langsung.
# org.json berasal dari framework Android, tidak perlu aturan keep.

-keepattributes *Annotation*
-dontwarn org.json.**
