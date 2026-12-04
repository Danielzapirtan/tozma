#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd -- "$SCRIPT_DIR/.." && pwd)"
GRADLE_VERSION="8.9"
GRADLE="${GRADLE:-$HOME/.local/opt/gradle-$GRADLE_VERSION/bin/gradle}"

if [[ ! -x "$GRADLE" ]]; then
    if command -v gradle >/dev/null 2>&1; then
        GRADLE="$(command -v gradle)"
    else
        printf 'Gradle not found. Run scripts/setup-android-tools.sh first.\n' >&2
        exit 1
    fi
fi

export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
exec "$GRADLE" -p "$PROJECT_DIR" :app:testDebugUnitTest "$@"
