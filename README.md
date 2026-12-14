# AkkuLog

Long-term Android battery and per-app energy tracker built with **Kotlin + Jetpack Compose** (Material 3 Expressive).

## Key Features
- **Lifetime Delta Tracking (Room / SQLite):** Records foreground & background mAh, durations, wakelocks, Wi-Fi/mobile split, and app update history (`versionCode`, `versionName`, `lastUpdateTime`) indefinitely across reboots and Android battery-stats resets.
- **On-Battery vs. On-Charger Separation:** Every delta is tagged with `isCharging` (`foregroundMah`/`backgroundMah` vs. `chargingFgMah`/`chargingBgMah`) so plugged-in usage never distorts discharge statistics.
- **Hybrid Data Provider (`AUTO` / `SHIZUKU` / `STANDARD_API`):**
  - `ShizukuBatteryProvider`: Reads `dumpsys batterystats --checkin` via a non-root `Shizuku` `UserService` (`IShellUserService.aidl`).
  - `StandardApiProvider`: Automatic fallback using `UsageStatsManager` + `BatteryManager` (`BATTERY_PROPERTY_CHARGE_COUNTER`, `BATTERY_PROPERTY_CURRENT_NOW`).
- **Baselines & Update-Correlated Anomalies:** 30-day rolling median baselines (split by Wi-Fi / Mobile), Day-1 `ApplicationInfo.category` benchmarks, and anomaly detection linked to recent app updates.
- **ETA Engine, Android 16 Live Updates & Quick Settings Tile:**
  - Discharging estimates (*Live Trend*, *Daily Mix*, *Pure Standby*) and charging ETAs to **80%** and **100%**.
  - **Android 16 (API 36)** Live Updates (`NotificationCompat.ProgressStyle`, `setRequestPromotedOngoing(true)`) with throttling and ongoing progress fallback below API 36.
  - `BatteryEtaTileService` displaying concise ETA in `Tile.subtitle` (API 29+).
- **Shizuku Power Actions (Best-Effort, Non-Root):** Device capability check plus per-app brakes (`force-stop`, standby bucket `rare`/`restricted`, `appops RUN_ANY_IN_BACKGROUND`) and configurable power profiles.
- **Export, Backup & Top-10 Languages:** RFC-4180 CSV export, versioned JSON backup/restore via Storage Access Framework, and Per-App Language support (`en`, `de`, `zh-CN`, `hi`, `es`, `fr`, `ar` RTL, `bn`, `pt-BR`, `ru`).

## Project Structure
- `:core:domain` — Pure Kotlin/JVM domain models, `DeltaEngine`, `BatteryStatsCheckinParser`, `BaselineEngine`, `EtaEngine`, `ExportSerializer`, and JUnit tests.
- `:app` — Android application (`compileSdk 36`, `minSdk 26`, `targetSdk 36`) with Room database, DataStore preferences, Shizuku AIDL `UserService`, WorkManager & BroadcastReceivers, Live Notification, QS Tile, and Material 3 Expressive Compose UI.

## Building & Testing
1. **Requirements:** JDK 17+ (tested with JDK 21) and Android SDK Platform 36 (`ANDROID_HOME` configured in environment or `local.properties`).
2. **Run pure-Kotlin domain unit tests (works without Android SDK):**
   ```powershell
   .\gradlew.bat :core:domain:test
   ```
3. **Build Debug APK & run Android unit tests (requires Android SDK 36):**
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
   ```

## Shizuku & Permissions Setup
- Grant **Usage Access** (`PACKAGE_USAGE_STATS`) for Standard API fallback.
- Grant **Notifications** (`POST_NOTIFICATIONS`) for Live Charging & anomaly alerts.
- Start **Shizuku** and grant permission inside AkkuLog *Settings* for exact `dumpsys batterystats --checkin` metrics and power brake actions.
