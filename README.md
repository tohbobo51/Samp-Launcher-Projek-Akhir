# SA-MP Dedicated Server Launcher (Android)

Launcher kustom SA-MP Android (`0.3.7-R4`) yang sudah dirombak menjadi **Custom Dedicated Server Client** dengan 3 pilar utama:
1. **Asset Updater Per File Satuan (`manifest.json` + SHA-256)** — antrean berurutan, `.tmp` + HTTP `Range` resume + retry 3×, penguncian tombol `PLAY` sampai 100% terverifikasi.
2. **UI Modern WebView/CEF Transparan (SPA)** — 1 layer transparan penuh layar dengan bridge dua arah (`window.SAMPBridge` ↔ `window.onServerEvent`), touch passthrough cerdas (`PassthroughFrameLayout` + `setInteractiveRects`), dan file UI dikelola `manifest.json` (`<externalFilesDir>/ui/index.html`).
3. **Mobile-First GitHub Actions Pipeline** — siap build APK otomatis lewat `.github/workflows/build.yml` tanpa PC.

## Konfigurasi Server (Edit dari Termux / MT Manager)
Ubah konstanta di `app/src/main/java/com/xyron/game/config/ServerConfig.java`:
- `SERVER_NAME`
- `SERVER_HOST`
- `SERVER_PORT`
- `MANIFEST_URL`

## Generate `manifest.json` (Termux)
```bash
python3 tools/generate_manifest.py ./server_assets https://cdn-kamu.com/samp 1.0.0
```
Upload seluruh isi `./server_assets/` (termasuk `manifest.json`, `ui/index.html`, dan custom `texdb/custom.img` / `.dff` / `.txd`) ke server/CDN Anda.

## Build APK Otomatis (GitHub Actions)
- Setiap `git push` ke branch `main` otomatis membangun `app-debug.apk` dan `app-release.apk` (download di tab **Actions → Artifacts**).
- Untuk APK *release* bertanda tangan, tambahkan GitHub Secrets berikut:
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- Untuk rebuild native `libSAMP.so` dari source `jni/jni/`, jalankan workflow manual (**Actions → Build SA-MP Android APK → Run workflow**) dan centang `build_native`.
