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
- linkpays.in (redirect JS di halaman)
- sfl.gl / khaddavi.net (alur form + API `/api/verify`, `/api/go`)
- rank1st.in (POST `newwpsafelink` + form `rtg` -> linkpays)
- sub2unlock.io (`a.get-link[href]`)
- Ekstraksi tujuan umum: meta refresh, `location.*`, `window.open`, `atob`, `destUrl`, redirect HTTP
- Shortener redirect HTTP biasa (manual redirect, buang `google.com/url`)
- Fallback WebView untuk gate yang butuh tantangan Cloudflare/JS interaktif
- Cache hasil di SharedPreferences, riwayat 8 terakhir
- UI gelap minimal dengan progress dan timer

## Batasan
- Bukan pengganti Chromium: Cloudflare Managed Challenge (rank1st.in, sfl.gl, work.ink) dan alur tugas lootlabs bisa gagal tanpa WebView.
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
