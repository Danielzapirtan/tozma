# Repository Instructions

## Android build and test

The Android project is in `android/`. It uses Kotlin, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, and Android SDK Platform 35. If the tools are not installed, inspect `android/scripts/setup-android-tools.sh`; it installs the SDK and Gradle under the user's home directory and asks for SDK license acceptance.

- Build a debug APK: from the repository root, `android/scripts/build-debug.sh`
- Run local JVM tests: `android/scripts/test-unit.sh`
- Run one JVM test: `android/scripts/test-unit.sh --tests 'ro.tozma.warehouses.ExampleTest.testName'`

There are currently no automated tests. The app has no lint configuration.

## Architecture and data flow

`android/app` is a single native Android application with a programmatic Kotlin UI in `MainActivity`. It fetches the public JSON directory from `data/warehouses.json` on the repository's `main` branch via `raw.githubusercontent.com`, validates its schema, and caches the latest successful response in app preferences for offline display. Google Maps links are opened through Android's `ACTION_VIEW` intent.

The JSON is the source of truth for directory entries. Keep its `schema_version` at `1`; every entry supplies a name, address, area, description, HTTPS map link, and verification flag. The starter entries are clearly identified as unverified map searches, not confirmed businesses. Only mark an entry verified after its details have been checked.

## Repository-specific details

- The app package and namespace are `ro.tozma.warehouses`.
- Keep tool installation or setup that reads/writes outside the repository in user-run scripts under `android/scripts/`; do not run those scripts during repository work.
- `spec.md` is ignored by the repository's `.gitignore`.
