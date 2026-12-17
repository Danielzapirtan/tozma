# Repository Instructions

## Build and test

The Android project is in `android/`. It uses Kotlin 2.0.21, Android Gradle Plugin
8.7.3, Gradle 8.9, JDK 17, `compileSdk`/`targetSdk` 35, and `minSdk` 23.

Run these commands from the repository root:

- Build the debug APK: `android/scripts/build-debug.sh`
- Run all local JVM tests: `android/scripts/test-unit.sh`
- Run one JVM test:
  `android/scripts/test-unit.sh --tests 'ro.tozma.warehouses.DirectoryLoaderTest.usesDownloadedDirectoryWithoutReadingCache'`
- Run Gradle directly:
  `ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}" $HOME/.local/opt/gradle-8.9/bin/gradle -p android :app:testDebugUnitTest`

The scripts use `$HOME/.local/opt/gradle-8.9/bin/gradle` and fall back to
`gradle` on `PATH`. The debug APK is written to
`android/app/build/outputs/apk/debug/app-debug.apk`.

If JDK 17 or the Android tools are missing, inspect
`android/scripts/setup-android-tools.sh` before running it. It installs Gradle
and Android SDK files under the user's home directory and asks for SDK license
acceptance; it is intentionally not run automatically during repository work.
There is no lint configuration.

## Architecture and data flow

`android/app` is a single native Android application. `MainActivity` owns the
programmatic UI, networking, JSON parsing, preference cache, and Google Maps
intent handling; there are no XML layout resources for the directory UI.
`DirectoryLoader.kt` contains the small, testable download/cache decision model:
a successful download wins, while a failed download falls back to a valid cache
and reports the refresh error.

At startup and on the `Reîncarcă` action, the app downloads
`data/warehouses.json` from the repository's `main` branch through
`raw.githubusercontent.com`, with a cache-busting query parameter. The latest
successful JSON is cached in shared preferences under `warehouse_directory`
/`directory_json` and reused for offline display. Google Maps links are opened
with `Intent.ACTION_VIEW`.

The unit tests for this fallback behavior are in
`android/app/src/test/kotlin/ro/tozma/warehouses/DirectoryLoaderTest.kt`.

## Directory JSON conventions

`data/warehouses.json` is the source of truth for directory entries and keeps
`schema_version` at `1`. `updated_at` is a `YYYY-MM-DD` string. Every warehouse
object supplies `name`, `address`, `area`, `description`, and `map_url`; HTTPS
is required for `map_url`, and `verified` defaults to `false` in the parser.

Starter entries are clearly marked as unverified Google Maps searches, not
confirmed businesses. Only set `verified: true` after the name, address, and
details have been checked.

## Repository-specific details

- The app package and namespace are `ro.tozma.warehouses`.
- Keep user-facing status and labels in Romanian, consistent with the existing
  UI and README.
- UI code is built with Android widget classes directly in Kotlin. Follow the
  existing `dp`, `text`, and `roundedBackground` helpers instead of introducing
  XML layouts for the directory screen.
- Preserve offline behavior: cache only a successful, schema-valid download,
  and preserve the download error when both download and cache are unavailable.
- `MainActivity` currently performs schema validation with `JSONObject`;
  validate required non-empty text and HTTPS map URLs when changing the format.
- The app reads the published `main` branch, not local repository JSON changes,
  while running without a new commit/push.
- Keep tool installation or setup that reads/writes outside the repository in user-run scripts under `android/scripts/`; do not run those scripts during repository work.
- `spec.md` is ignored by the repository's `.gitignore`.
