# Bypass Android (Beta)

Aplikasi Android lokal untuk membuka link shortener / gate. Tidak butuh server/VPS.
Resolusi HTTP murni jalan di device; halaman yang butuh JS/interaksi dibuka di WebView bawaan.

> **Status: Beta** — fitur inti sudah jalan, tetapi beberapa gate JS/Cloudflare masih bisa gagal dan tampilan/API bisa berubah.

## Download

APK debug beta tersedia di halaman [Releases](../../releases). Install manual di Android (aktifkan "Install unknown apps").

## Fitur
- Linkvertise (GraphQL langsung) + cache lokal
- subtounlock.com (ambil `destUrl`)
- sub4unlock.com / sub4unlock.pro (JS `fun2`/`fun9`)
- Shortener redirect HTTP biasa (manual redirect, buang `google.com/url`)
- Fallback WebView untuk gate JS (sub2unlock, sfl.gl/khaddavi, dll)
- Cache hasil di SharedPreferences, riwayat 8 terakhir
- UI gelap minimal dengan progress dan timer

## Batasan
- Bukan pengganti Chromium: Cloudflare Managed Challenge (sfl.gl/work.ink) dan alur tugas lootlabs yang rumit bisa gagal di WebView.
- Rate limit Linkvertise mengikuti IP device; cache lokal menyimpan hasil yang pernah berhasil.
- Link artikel khaddavi tanpa short code sfl.gl belum didukung.

## Build
```
.\gradlew.bat assembleDebug
```
APK: `app\build\outputs\apk\debug\app-debug.apk`

Install ke device:
```
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
