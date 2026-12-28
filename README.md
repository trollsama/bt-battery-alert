# BT Battery Alert

A minimal, zero-bloat native Android app written in Kotlin (plain XML UI, no AndroidX, Compose, or Material dependencies) that monitors connected Bluetooth device battery levels and sends a high-priority notification when a device drops below a configurable threshold.

> **Made entirely using [Google Antigravity](https://antigravity.google).**

## Download

Grab the latest APK (`BTBatteryAlert-v1.1.apk`) from [GitHub Releases](https://github.com/trollsama/bt-battery-alert/releases/latest).

## Features

- **Zero-bloat footprint:** Pure Android framework APIs + Kotlin stdlib only (`dependencies {}` is empty). Debug APK is ~822 KB.
- **Event-driven, negligible battery drain:** Runs a lightweight `connectedDevice` foreground service with a dynamic `BroadcastReceiver` — no polling loops, timers, wake locks, or active Bluetooth scanning.
- **Broadcast & reflection support:**
  - Listens for `android.bluetooth.device.action.BATTERY_LEVEL_CHANGED` (`android.bluetooth.device.extra.BATTERY_LEVEL`).
  - Tracks `BluetoothDevice.ACTION_ACL_CONNECTED` and `ACTION_ACL_DISCONNECTED`.
  - Falls back to `device.getBatteryLevel()` via reflection on connect and on service start, ignoring invalid readings outside `0..100`.
- **Smart debouncing with hysteresis:** Notifies once per drop below the threshold per device MAC address. Resets only after the battery climbs back above `threshold + 5%`, or after the device disconnects and reconnects.
- **Configurable global & per-device thresholds:** Editable global numeric threshold persisted in `SharedPreferences` (default `20%`, valid range `1–99%`), plus optional per-device custom overrides via **Set Alert** next to any tracked device (with one-tap reset to default).
- **Simple, direct UI:**
  - Live permission status indicators for Bluetooth, Notifications, and Battery Optimization with Grant / Settings / Ignore buttons.
  - Start / Stop monitoring switch (persisted across reboots).
  - Live list of tracked Bluetooth devices showing name, MAC address, connection status, last reported battery percentage, and timestamp.
  - **Send Test Notification** button to verify alerts immediately.
- **Auto-start on boot:** `BOOT_COMPLETED` receiver restarts monitoring if it was enabled and `BLUETOOTH_CONNECT` permission is granted.

## Requirements & Permissions

- **Android versions:** `minSdk 26` (Android 8.0), `targetSdk 35` / `compileSdk 35` (Android 15).
- **Permissions:**
  - `BLUETOOTH` & `BLUETOOTH_ADMIN` (capped at `maxSdkVersion="30"`).
  - `BLUETOOTH_CONNECT` (runtime permission on Android 12+).
  - `POST_NOTIFICATIONS` (runtime permission on Android 13+).
  - `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_CONNECTED_DEVICE` (Android 14+ foreground service compliance).
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (optional exemption so Android keeps the passive receiver alive).
  - `RECEIVE_BOOT_COMPLETED` (auto-start on reboot when monitoring is enabled).

On Android 13+, the dynamic receiver is registered with `Context.RECEIVER_EXPORTED`, and foreground service startup guards against missing `BLUETOOTH_CONNECT` permission.

## Build Instructions

Prerequisites: **JDK 17** and **Android SDK 35** (configured via `ANDROID_HOME` or `local.properties`).

### Linux / macOS

```bash
./gradlew assembleDebug
```

### Windows (PowerShell)

```powershell
.\gradlew.bat assembleDebug
```

The generated debug APK will be located at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Project Structure

```text
app/src/main/java/com/btbattery/alert/
├── BatteryMonitorService.kt   # connectedDevice foreground service & BroadcastReceiver
├── BootReceiver.kt            # BOOT_COMPLETED auto-start receiver
├── DeviceBatteryStore.kt      # Thread-safe per-MAC state store with debouncing & hysteresis
├── MainActivity.kt            # Minimal XML UI, permissions, settings, and live device list
├── NotificationHelper.kt      # Service & high-priority "Low Bluetooth Battery" channels
└── Prefs.kt                   # SharedPreferences helper for threshold & service state
```

## Attribution

- **Author:** [trollsama](https://github.com/trollsama)
- **Built with:** This project was **made entirely using Google Antigravity**.
- **License:** [MIT License](LICENSE)
