# Quicky

Multi-interface bonded Android downloader that aggregates bandwidth across Wi-Fi, 5G/Cellular, USB-C Ethernet, and Dual-STA Secondary Wi-Fi (Android 13+).

## Key Capabilities

- **HTTP/1.1 Multi-TCP Bonding**: Uses per-interface `ConnectivityManager.NetworkCallback` bindings with `OkHttpClient` configured for `Protocol.HTTP_1_1` (`ConnectionPool(16, 2m)`, `maxRequests = 64`, `maxRequestsPerHost = 16`), forcing separate TCP sockets per stream across all active radios.
- **Dynamic Chunking & Slow-Tail Splitting**: Automatically scales block size by file size (`512 KB` for `< 10 MB`, `2 MB` for `10–100 MB`, `4 MB` for `100 MB–1 GB`, `8 MB` for `> 1 GB`), ramps per-interface streams dynamically (`4`–`8` on Wi-Fi/Ethernet, `2`–`4` on Cellular), and splits the largest remaining in-flight block (`>= 512 KB`) during the tail phase using lock-free `FileChannel` positional writes.
- **Channel Selection & Cellular Cap**: Tap any network channel card before downloading to include/exclude it, and set an optional Cellular data cap.
- **Pause/Resume & Persistent History**: Saves block progress in `.quicky.json` session metadata for resumable downloads, and tracks completed downloads in `quicky_history.json` (up to 50 recent items).
- **Public `Downloads/Quicky` Export & Share-to-Quicky**: Exports completed files via `MediaStore.Downloads` to `Downloads/Quicky` on Android 10+ and accepts shared `text/plain` links via `ACTION_SEND`.
- **Background Resilience**: Runs inside a `dataSync` foreground service (`DownloadService`) with `PARTIAL_WAKE_LOCK` and `WIFI_MODE_FULL_HIGH_PERF` locks during active downloads.

## Requirements

- **Android**: Android 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`)
- **Build Toolchain**: JDK 17, Android SDK 35, Gradle 8.14

## Build & Test Commands

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

Build debug APK:

```bash
./gradlew assembleDebug
```

Build signed release APK (requires `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`; otherwise produces an unsigned release APK):

```bash
./gradlew assembleRelease
```

On Windows PowerShell, use `.\gradlew.bat` in place of `./gradlew`.

## Known OS & Server Limits

- **Range Support**: Multi-stream bonding requires the server to support `206 Partial Content` (`Range` requests); servers without range support automatically fall back to single-stream download with live telemetry.
- **Dual-STA Secondary Wi-Fi**: Requires Android 13+ (`API 33+`) and hardware/ROM support (`WifiManager.isStaConcurrencyForMultiInternetSupported`).
- **Cellular + Wi-Fi Concurrency**: Some OEM ROMs tear down cellular data while Wi-Fi is connected unless **"Mobile data always active"** is enabled in Android Developer Options.
