# Bypass Android (Beta)

A fully on-device Android app that resolves link shorteners / gate links. No server or VPS needed.
Plain HTTP resolution runs on the device; pages that require JS or interaction open in the built-in WebView.

> **Status: Beta** — core features work, but some JS/Cloudflare gates may still fail and the UI/API may change.

## Download

Download the beta debug APK: [`bypass-android-v0.1.0-beta-debug.apk`](https://github.com/ilhamdar1/bypass-android/releases/download/v0.1.0-beta/bypass-android-v0.1.0-beta-debug.apk) ([release page](https://github.com/ilhamdar1/bypass-android/releases/tag/v0.1.0-beta)). Install it manually on Android (enable "Install unknown apps").

## Features
- Linkvertise (direct GraphQL) + local cache
- subtounlock.com (reads `destUrl`)
- sub4unlock.com / sub4unlock.pro (JS `fun2`/`fun9`)
- linkpays.in (redirect JS on the page)
- sfl.gl / khaddavi.net (form flow + `/api/verify`, `/api/go` APIs)
- rank1st.in (POST `newwpsafelink` + form `rtg` -> linkpays)
- sub2unlock.io (`a.get-link[href]`)
- Generic destination extraction: meta refresh, `location.*`, `window.open`, `atob`, `destUrl`, HTTP redirects
- Plain HTTP shortener redirects (manual redirects, strips `google.com/url`)
- WebView fallback for gates that need Cloudflare challenges / interactive JS
- Result cache in SharedPreferences, last 8 history entries
- Minimal dark UI with progress and timer

## Limitations
- Not a Chromium replacement: Cloudflare Managed Challenges (rank1st.in, sfl.gl, work.ink) and complex lootlabs tasks may fail without WebView.
- Linkvertise rate limits follow the device IP; the local cache keeps previously resolved results.
- khaddavi article links without an sfl.gl short code are not supported yet.

## Build
```
.\gradlew.bat assembleDebug
```
APK: `app\build\outputs\apk\debug\app-debug.apk`

Install to a device:
```
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
