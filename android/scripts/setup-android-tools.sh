#!/usr/bin/env bash
set -euo pipefail

# Review or edit these versions/paths before running. Defaults use your home
# directory; the script does not modify system packages or repository files.
# Optional Debian/Ubuntu prerequisite commands (review and run separately):
# sudo apt-get update
# sudo apt-get install -y openjdk-17-jdk curl unzip
GRADLE_VERSION="8.9"
ANDROID_CMDLINE_TOOLS="11076708"
ANDROID_PLATFORM="35"
ANDROID_BUILD_TOOLS="35.0.0"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
GRADLE_ROOT="${GRADLE_ROOT:-$HOME/.local/opt}"

for tool in curl unzip java; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        printf 'Missing prerequisite: %s\n' "$tool" >&2
        printf 'Install a JDK 17 and the listed utilities, then rerun this script.\n' >&2
        exit 1
    fi
done

java_version="$(java -version 2>&1 | head -n 1)"
printf 'Using %s\n' "$java_version"
printf 'Android SDK location: %s\n' "$ANDROID_SDK_ROOT"

mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools" "$GRADLE_ROOT"
mkdir -p "$HOME/.cache"

if [[ ! -x "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]]; then
    temporary_directory="$(mktemp -d "$HOME/.cache/tozma-android-setup.XXXXXX")"
    trap 'rm -rf "$temporary_directory"' EXIT
    curl -fL \
        "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS}_latest.zip" \
        -o "$temporary_directory/android-command-line-tools.zip"
    unzip -q "$temporary_directory/android-command-line-tools.zip" -d "$temporary_directory"
    mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools/latest"
    mv "$temporary_directory/cmdline-tools/." "$ANDROID_SDK_ROOT/cmdline-tools/latest/"
    rm -rf "$temporary_directory"
    trap - EXIT
fi

gradle_directory="$GRADLE_ROOT/gradle-$GRADLE_VERSION"
if [[ ! -x "$gradle_directory/bin/gradle" ]]; then
    temporary_directory="$(mktemp -d "$HOME/.cache/tozma-android-setup.XXXXXX")"
    trap 'rm -rf "$temporary_directory"' EXIT
    curl -fL \
        "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" \
        -o "$temporary_directory/gradle.zip"
    unzip -q "$temporary_directory/gradle.zip" -d "$temporary_directory"
    mv "$temporary_directory/gradle-$GRADLE_VERSION" "$gradle_directory"
    rm -rf "$temporary_directory"
    trap - EXIT
fi

sdkmanager="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
"$sdkmanager" --sdk_root="$ANDROID_SDK_ROOT" \
    "platform-tools" \
    "platforms;android-${ANDROID_PLATFORM}" \
    "build-tools;${ANDROID_BUILD_TOOLS}"

printf '\nAccept Android SDK licenses when prompted:\n'
"$sdkmanager" --sdk_root="$ANDROID_SDK_ROOT" --licenses

printf '\nTools installed. Build with:\n'
printf 'ANDROID_SDK_ROOT="%s" "%s/bin/gradle" -p android :app:assembleDebug\n' \
    "$ANDROID_SDK_ROOT" "$gradle_directory"
