#!/usr/bin/env sh
set -eu

if [ -z "${JAVA_HOME:-}" ]; then
    echo 'JAVA_HOME is not set. Point it to JDK 17.' >&2
    exit 1
fi
if [ ! -x "$JAVA_HOME/bin/java" ]; then
    echo "java not found under JAVA_HOME: $JAVA_HOME" >&2
    exit 1
fi

version_text="$("$JAVA_HOME/bin/java" -version 2>&1)"
major="$(printf '%s\n' "$version_text" | awk -F '"' '/version/ {print $2; exit}' | cut -d. -f1)"
if [ -z "$major" ] || [ "$major" -lt 17 ]; then
    echo "JDK 17 or newer is required. Found: $major" >&2
    exit 1
fi

if [ -z "${ANDROID_HOME:-}" ]; then
    echo 'ANDROID_HOME is not set. Point it to the Android SDK.' >&2
    exit 1
fi
if [ ! -d "$ANDROID_HOME/platforms/android-36" ]; then
    echo "Android SDK platform 36 is missing under $ANDROID_HOME" >&2
    exit 1
fi
if [ ! -d "$ANDROID_HOME/build-tools/36.0.0" ]; then
    echo "Android build-tools 36.0.0 is missing under $ANDROID_HOME" >&2
    exit 1
fi

printf 'JAVA_HOME=%s (major %s)\nANDROID_HOME=%s\nEnvironment check passed.\n' \
    "$JAVA_HOME" "$major" "$ANDROID_HOME"
