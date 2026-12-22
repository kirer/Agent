$ErrorActionPreference = 'Stop'

$package = 'com.github.kirer.agent'
$component = "$package/.MainActivity"

function Get-AgentPid {
    $output = & adb shell pidof $package 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $output) {
        return ''
    }
    return ($output -join ' ').Trim()
}

adb shell input keyevent KEYCODE_WAKEUP | Out-Null
adb shell wm dismiss-keyguard | Out-Null
Start-Sleep -Seconds 1

adb shell am start -W -n $component | Out-Null
Start-Sleep -Seconds 2
$initial = Get-AgentPid
Write-Output "initialPid=$initial"

adb shell input keyevent KEYCODE_HOME | Out-Null
Start-Sleep -Seconds 3
$afterHome = Get-AgentPid
Write-Output "afterHomePid=$afterHome"

adb shell input keyevent KEYCODE_POWER | Out-Null
Start-Sleep -Seconds 10
$afterScreenOff = Get-AgentPid
Write-Output "afterScreenOffPid=$afterScreenOff"

adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 1
adb shell wm dismiss-keyguard | Out-Null
Start-Sleep -Seconds 1
$afterWake = Get-AgentPid
Write-Output "afterWakePid=$afterWake"

adb shell am force-stop $package | Out-Null
Start-Sleep -Seconds 1
$afterForceStop = Get-AgentPid
Write-Output "afterForceStopPid=$afterForceStop"

Write-Output 'Observation only: compare PID survival and record device limits. Force-stop is expected to end the process.'
exit 0
