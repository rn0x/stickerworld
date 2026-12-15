#requires -Version 5.1
<#
.SYNOPSIS
  Installs the debug APK and launches the app.
.DESCRIPTION
  Use -SelfTest to launch the native codec self-test screen (debug builds only)
  and print its report from logcat.
#>
[CmdletBinding()]
param(
    [string]$Apk = "app\build\outputs\apk\debug\app-debug.apk",
    [string]$Package = "com.rn0x.stickerworld.debug",
    [switch]$SelfTest
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "C:\Android\sdk" }
$adb = Join-Path $sdk "platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = (Get-Command adb -ErrorAction SilentlyContinue).Source }
if (-not $adb) { throw "adb not found." }
if (-not (Test-Path $Apk)) { throw "APK not found: $Apk - run build-debug first." }

$devices = & $adb devices
if (-not ($devices -match "\tdevice")) { throw "No device/emulator connected." }

Write-Host "==> installing $Apk" -ForegroundColor Cyan
& $adb install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "Install failed." }

if ($SelfTest) {
    Write-Host "==> launching codec self-test" -ForegroundColor Cyan
    & $adb logcat -c
    & $adb shell am start -n "$Package/com.stickerworld.app.debugtools.CodecSelfTestActivity"
    Start-Sleep -Seconds 10
    & $adb logcat -d -s CodecSelfTest:I | Select-Object -Last 20
    exit 0
}

Write-Host "==> launching $Package" -ForegroundColor Cyan
& $adb shell monkey -p $Package -c android.intent.category.LAUNCHER 1 | Out-Null
Write-Host "OK" -ForegroundColor Green
