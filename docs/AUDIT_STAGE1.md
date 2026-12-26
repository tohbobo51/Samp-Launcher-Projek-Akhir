# Tahap 1 — Audit Source Code Awal (`fd5d9c6`)

- **Basis SA-MP:** `0.3.7-R4` (`SAMP_VERSION` di `jni/jni/main.h:24`, protokol `iVersion = 4057` di `jni/jni/net/netgame.cpp:516`). Bukan 0.3.DL / open.mp client.
- **Gradle & SDK:** Gradle Wrapper `8.6`, AGP `8.4.0`, `compileSdkVersion 33`, `minSdk 21`, `targetSdk 28`.
- **NDK:** `APP_ABI := armeabi-v7a`, `APP_PLATFORM := android-16`, `APP_STL := c++_static`, `-std=c++14 -O2 -mfloat-abi=soft`. `externalNativeBuild` di `app/build.gradle` awalnya dikomentari (`libSAMP.so` 2.1 MB prebuilt).
- **Struktur Awal:** 66 file Java (0 Kotlin), 149 file C/C++, 158 MB `jniLibs/armeabi-v7a` (142 MB bloat `libomp_*.so`/`libpawn*.so`), 22 MB `assets` (duplikat `interfaces/interfaces/`, `editor-runtime/`, `host-runtime/`, `socialclub/`).
- **Titik Integrasi Custom Skin/Model:** `OS_FileOpen_hook`, `CStream_InitImageList_hook` (slot `TEXDB\CUSTOM.IMG`), dan `CGame__InitialiseRenderWare_hook` di `jni/jni/game/hooks.cpp`.
- **Titik Integrasi WebView/CEF SPA:** Mengganti 4 `WebView` terpisah + stub `SAMPMobileCef` (`ID_CUSTOM_CEF = 252`) menjadi 1 `WebView` transparan SPA lokal dengan `window.SAMPBridge` <-> `window.onServerEvent`.
