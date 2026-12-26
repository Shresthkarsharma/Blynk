# Blynk

Bluetooth audio companion for Android built with Kotlin and Jetpack Compose. Blynk monitors paired Bluetooth headphones and earbuds, shows customizable floating popup cards over the Home Screen and other apps, tracks best-effort battery telemetry, posts low-battery alerts, and provides a resizable Home Screen widget.

## Popup Overlay Architecture & Permissions

Blynk intentionally uses Android's **Display over other apps** (`SYSTEM_ALERT_WINDOW`) permission to render `TYPE_APPLICATION_OVERLAY` popup cards directly over the Home Screen and active apps without stealing keyboard focus.

- **Explicit user opt-in:** Onboarding on the Devices screen and the Popups section in Alerts explain that **Display over other apps** is required to float cards outside Blynk.
- **Fail-closed fallback:** `FloatingOverlayWindowManager.surfacePopupCard` checks `Settings.canDrawOverlays(context)` before adding any overlay window. When overlay access is not granted, popups are delivered only in-app while foregrounded (or queued for next resume), and `AuraPodNotifier` falls back to a standard system notification for low-battery alerts (when notification permission is granted).

## Bluetooth & Best-Effort Battery Telemetry

- **Bonded-device validation:** `BluetoothEventReceiver` verifies every Bluetooth connection, battery-level, and bond-state broadcast against `BluetoothAdapter.bondedDevices` (with brief retry for OS bond-list propagation) before updating Room state or dispatching popups.
- **Honest battery reporting:** Headset battery telemetry varies by OEM and Android version. Unavailable readings remain explicitly `Battery unavailable` / `N/A` (never inferred as `100%` or `Live`), split Left/Right indicators appear only when distinct per-bud values are reported, and connected/last-known cards display relative `Updated ...` timestamps from `batteryUpdatedAt`.

## Build & Signing Configuration

- **Debug builds:** For local emulator runs, keep the project's configured `debugConfig` signing in `app/build.gradle.kts`.
- **Release builds:** Configure the upload keystore and credentials using the release signing environment variables expected by `app/build.gradle.kts` (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, with `keyAlias = "upload"`). Do not commit keystores, passwords, or API keys.

## No Gemini / External API Key Required

Blynk runs locally on-device with Room and Android Bluetooth APIs and does not call the Gemini API, so the Secrets Gradle plugin and `GEMINI_API_KEY` setup are not used.
