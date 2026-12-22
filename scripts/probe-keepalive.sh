#!/usr/bin/env sh
set -eu

package="com.github.kirer.agent"
component="$package/.MainActivity"

pid_of() {
    adb shell pidof "$package" 2>/dev/null | tr -d '\r' || true
}

adb shell input keyevent KEYCODE_WAKEUP >/dev/null
adb shell wm dismiss-keyguard >/dev/null
sleep 1

adb shell am start -W -n "$component" >/dev/null
sleep 2
printf 'initialPid=%s\n' "$(pid_of)"

adb shell input keyevent KEYCODE_HOME >/dev/null
sleep 3
printf 'afterHomePid=%s\n' "$(pid_of)"

adb shell input keyevent KEYCODE_POWER >/dev/null
sleep 10
printf 'afterScreenOffPid=%s\n' "$(pid_of)"

adb shell input keyevent KEYCODE_WAKEUP >/dev/null
sleep 1
adb shell wm dismiss-keyguard >/dev/null
sleep 1
printf 'afterWakePid=%s\n' "$(pid_of)"

adb shell am force-stop "$package" >/dev/null
sleep 1
printf 'afterForceStopPid=%s\n' "$(pid_of)"

printf '%s\n' 'Observation only: compare PID survival and record device limits. Force-stop is expected to end the process.'
