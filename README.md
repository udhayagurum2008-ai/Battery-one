# Battery Guard

A privacy-first, **100% offline** Android battery monitor built with Kotlin, Jetpack Compose (Material 3), and Room.

## Features

- **Live Telemetry Dashboard:** Real-time charge level gauge, temperature, voltage, instantaneous current, charging wattage, and honest **time-to-full / time-remaining** estimates. Values unavailable from device hardware are shown as *Not available* (never fabricated).
- **Event-Driven Background Monitor:** Lightweight foreground service listening exclusively to Android `ACTION_BATTERY_CHANGED` broadcasts — zero polling loops, zero wake locks, and automatic restart after reboot.
- **Customizable Alerts & Alarms:**
  - Configurable warm warning and overheat loud alarm thresholds with hysteresis.
  - Configurable **charge-limit alarm slider (60%–100%)** with optional 100% full-charge reminder.
  - Independent alarm tracking so dismissing one loud alarm never silences another active alarm.
- **Charging History & Speed Charts:** Local Room database recording sessions (duration, charge delta, peak temperature, power source), per-session **charging wattage curves**, and one-tap CSV export via Android's Storage Access Framework (no storage permission required).
- **Usage & Cycle Analytics:** Hardware cycle count (Android 14+) or hysteresis-protected cycles since install, 7-day battery drain chart, screen-on time, and estimated per-app battery use (optional `PACKAGE_USAGE_STATS`).
- **Battery Health & Trend History:** Rolling capacity estimation from hardware charge-counter samples (exact bounded double buffer with zero rounding drift), automatic reset when design capacity changes, and a **health trend chart** over time.

## Privacy Guarantee

- **Zero `INTERNET` permission** — nothing ever leaves your device.
- No ads, analytics SDKs, Firebase services, trackers, or cloud sync.
- Automatic database retention pruning (90 days for raw `battery_events`, 365 days for `health_samples`).
- Local charging history database is excluded from cloud backups in `data_extraction_rules.xml` and `backup_rules.xml`.

## Permissions Used

| Permission | Purpose |
| --- | --- |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps the event-driven `ACTION_BATTERY_CHANGED` listener active offline. |
| `POST_NOTIFICATIONS` (optional, Android 13+) | Required to show the quiet ongoing status notification, alerts, and daily summary. |
| `RECEIVE_BOOT_COMPLETED` | Restarts monitoring after reboot if enabled by the user. |
| `VIBRATE` | Vibration feedback for temperature and charge alarms. |
| `PACKAGE_USAGE_STATS` (optional, user-granted) | Estimates screen-on time and per-app battery usage on-device. |

## Build & Test

Requires JDK 21 and Android SDK (API 37). No local keystore is required for debug, unit tests, lint, or unsigned release verification.

```bash
# Run unit tests (including Robolectric tests)
./gradlew testDebugUnitTest

# Run Android Lint
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug

# Build release APK with R8 minification & resource shrinking
./gradlew assembleRelease
```

To produce a signed release APK locally or in CI, provide:
`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, and optionally `KEY_ALIAS` (defaults to `upload`).

GitHub Actions (`.github/workflows/android-ci.yml`) automatically runs unit tests, Android Lint, debug APK build, and R8 release APK verification on every push and pull request and uploads downloadable APK artifacts.
