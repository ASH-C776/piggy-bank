# Piggy Bank · Native Android Client

A standalone Kotlin + Jetpack Compose client for the Piggy Bank self-hosted family points system. It connects to the same NAS server as the web app and mirrors data locally for offline reading and queued writes.

## Requirements

- Android 8.0 (API 26) or newer
- JDK 17, Android SDK 34, Gradle 8.7 (wrapper included)
- A running Piggy Bank server (v1.5.6+ recommended for offline sync)

## Build

```bash
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew testDebugUnitTest
```

Release signing reads `keystore.properties` in this directory (not committed). Without it, release builds are unsigned. Both debug and release use the same signing config when the file exists so in-app updates can replace installed builds.

The app connects to your NAS address configured on the first-run setup screen; `DEFAULT_BASE_URL` in `SessionStore.kt` is only a starting placeholder.

## Versioning

`versionName` is `MAJOR.MINOR.PATCH`; `versionCode = MAJOR * 10000 + MINOR * 100 + PATCH`. Debug builds add a `-mNN` suffix to `versionName` only. `UpdateInfo.kt` must keep the same formula as `app/build.gradle.kts`.

## Project Structure

- `app/build.gradle.kts` — Module build script, version formula, signing config, and dependencies.
- `gradle/libs.versions.toml` — Version catalog for AndroidX, Compose, Room, DataStore, and OkHttp.
- `app/src/main/AndroidManifest.xml` — App manifest, permissions, and FileProvider for APK installation.
- `app/src/main/java/com/piggybank/app/PiggyApp.kt` — Application container wiring database, API, session, sync, and realtime client.
- `app/src/main/java/com/piggybank/app/MainActivity.kt` — Compose host activity.
- `data/local/` — Room entities, DAOs, and database for the local mirror and outbox.
- `data/remote/` — OkHttp REST client, authenticated call helpers, and DTOs.
- `data/session/` — DataStore-backed credentials and server address.
- `data/sync/` — Outbox queue, sync engine, pull applier, WorkManager worker, connectivity monitor, and WebSocket realtime client.
- `ui/theme/` — Design tokens, typography, theme, and motion specifications.
- `ui/components/` — Reusable glass cards, buttons, icons, date/time fields, badges, and empty states.
- `ui/growth/` — Growth charts and Chinese child growth standards tables.
- `ui/nav/` — Top-level navigation host.
- `ui/screen/` — Parent and child screens, overlays, and dialogs.
- `update/` — Release checks, update eligibility, download management, and APK installer.
- `app/src/main/res/drawable/` — Material vector icons used for functional and status glyphs.
- `app/src/main/res/font/` — Bundled Quicksand body and ZCOOL KuaiLe display fonts (SIL OFL 1.1).
- `app/src/test/` — Unit tests for the version comparison rules.

## License

MIT License, same as the root project. Bundled fonts are licensed under SIL Open Font License 1.1; Material icons under Apache License 2.0.
