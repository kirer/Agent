#!/usr/bin/env sh
set -eu

cd "$(dirname "$0")/.."

./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain

apk="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$apk" ]; then
    echo "Debug APK was not produced: $apk" >&2
    exit 1
fi

printf 'APK: %s\n' "$apk"
