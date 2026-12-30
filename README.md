# PhoneCareCheck

**PhoneCareCheck** is a privacy-first Android device health diagnostics, battery telemetry, and system troubleshooting app built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, and CameraX.

## Core Principles
- **Real Hardware Measurements Only**: Uses Android `BatteryManager`, `StatFs`, `PowerManager` thermal APIs, `SensorManager`, `ActivityManager`, `ConnectivityManager`, `CameraX`, `CameraManager`, `AudioTrack`, and `AudioRecord`.
- **Transparent Data Provenance**: Every diagnostic metric distinguishes between `MEASURED`, `OEM REPORTED`, `ESTIMATED`, and `UNAVAILABLE` (when restricted by Android SELinux or OEM firmware).
- **Privacy & Safety**: 100% on-device processing. No root required, no cloud uploads, no broad storage permissions, and no destructive automatic actions.

## Modules
1. **Dashboard** — Auto-detected device identity, live health score gauge, telemetry grid, shortcuts, and latest saved diagnostic report.
2. **Battery Care** — Real-time current (`mA`), average current, voltage (`mV`), power (`W`), temperature, cycle count (API 34+), design capacity estimate, live charts, **Calibration Assistant** (safe non-destructive fuel-gauge accuracy checks), and local history log.
3. **Storage Health** — `StatFs` capacity analysis, cache estimate, safe opt-in sequential read/write speed benchmark (temporary file inside `cacheDir`, deleted immediately), and NAND wear transparency notice.
4. **Temperature** — Battery temperature, Android 10+ thermal status, Android 11+ thermal headroom, read-only probe of exposed thermal zones, live trend graph, and cooling guidance.
5. **Device Info** — Full hardware, SoC, kernel, build, RAM, display refresh modes, connectivity, and system feature flags.
6. **Display & Color** — Full-screen dead/stuck pixel & uniformity patterns (RGB, White, Black, Yellow, Cyan, Magenta, Grayscale) plus interactive multi-touch tracking canvas.
7. **Hardware Test** — Rear/Front CameraX preview, flashlight torch, microphone acoustic dB meter, loudspeaker & earpiece test tones, vibration pulse, fingerprint check, physical button detection, and sensor shortcuts.
8. **Sensor Test** — Live streaming viewer for every sensor exposed by `SensorManager`.
9. **System Diagnostics** — OS, kernel, thermal, battery, memory, storage, sensor, network, and display evaluation with safe Android Settings shortcuts.
10. **Repair Assistant** — OEM-aware guided troubleshooting for Samsung, Xiaomi, Redmi, POCO, OPPO, Realme, Vivo, OnePlus, Google Pixel, Infinix, Tecno, itel, Motorola, and Generic Android.
11. **Diagnostic Reports** — Saved Room database reports with detailed findings, delete single, or clear all history.
12. **Settings** — Dark/Light/System theme, °C/°F units, sampling interval (1–10s), thermal alert threshold, transparent permission hub, and history wipe.

## Build & Run
```bash
# Build debug APK
./gradlew assembleDebug

# Build release bundle / APK (requires signing env vars)
./gradlew assembleRelease
```

## GitHub Actions CI/CD
A workflow is configured at `.github/workflows/android-build.yml`:
- Runs automatically on pushes and pull requests to `main`/`master`, and can be triggered manually via **workflow_dispatch**.
- Installs the **latest Node.js** (`current`), **Java 21 (Temurin)**, **Android SDK** (`platform-tools`, latest `build-tools`, and matching API 37 platform), and cached **Gradle**.
- Runs unit tests and uploads `PhoneCareCheck-debug-apk` as a downloadable artifact.
- Manual dispatch also runs a signed release job when these repository secrets are set: `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` (alias `upload`).

## Architecture
- `com.example.domain.model` — Immutable diagnostic & telemetry models
- `com.example.domain.engine` — `DiagnosticCoreEngine` & `DeviceCompatibilityLayer`
- `com.example.hardware` — Real Android SDK hardware providers
- `com.example.data.local` & `com.example.data.repository` — Room DB & DataStore Preferences
- `com.example.ui` — Jetpack Compose Material 3 screens, adaptive navigation shell, custom Canvas charts & gauges
