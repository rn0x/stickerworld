#requires -Version 5.1
<#
.SYNOPSIS
  Verifies the build environment (JDK / Android SDK / NDK) and installs missing pieces.
#>
[CmdletBinding()]
param(
    [string]$AndroidSdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "C:\Android\sdk" }),
    [string]$NdkVersion = "27.2.12479018",
    [switch]$SkipInstall
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

function Write-Step([string]$Text) { Write-Host "==> $Text" -ForegroundColor Cyan }
function Write-Ok([string]$Text) { Write-Host "  OK  $Text" -ForegroundColor Green }
function Write-Warn2([string]$Text) { Write-Host "  !!  $Text" -ForegroundColor Yellow }

Write-Step "JDK"
$java = Get-Command java -ErrorAction SilentlyContinue
if (-not $java) { throw "java is not on PATH. Install JDK 17." }
$versionText = (& java -version 2>&1 | Out-String)
Write-Ok $versionText.Trim().Split("`n")[0]
if ($versionText -notmatch 'version "(\d+)') { throw "Cannot read Java version." }
$major = [int]$Matches[1]
if ($major -lt 17) { throw "JDK 17+ required. Found: $major" }

Write-Step "Android SDK"
if (-not (Test-Path $AndroidSdk)) { throw "Android SDK not found: $AndroidSdk" }
Write-Ok $AndroidSdk
$env:ANDROID_HOME = $AndroidSdk
$env:ANDROID_SDK_ROOT = $AndroidSdk

$sdkManager = Join-Path $AndroidSdk "cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkManager)) {
    $sdkManager = Get-ChildItem (Join-Path $AndroidSdk "cmdline-tools") -Recurse -Filter "sdkmanager.bat" -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $sdkManager) { throw "sdkmanager not found. Install cmdline-tools." }

$required = @(
    "platforms;android-36",
    "build-tools;35.0.0",
    "platform-tools",
    "cmake;3.22.1",
    "ndk;$NdkVersion"
)

Write-Step "Required packages"
$missing = New-Object System.Collections.Generic.List[string]
foreach ($pkg in $required) {
    $leaf = ($pkg -split ';')[-1]
    $probe = switch -Wildcard ($pkg) {
        "platforms;*"   { Join-Path $AndroidSdk "platforms\$leaf" }
        "build-tools;*" { Join-Path $AndroidSdk "build-tools\$leaf" }
        "cmake;*"       { Join-Path $AndroidSdk "cmake\$leaf" }
        "ndk;*"         { Join-Path $AndroidSdk "ndk\$leaf" }
        default         { $null }
    }
    if ($probe -and (Test-Path $probe)) { Write-Ok $pkg; continue }
    if ($SkipInstall) { Write-Warn2 "$pkg missing (skipped)"; continue }
    $missing.Add($pkg)
}

if ($missing.Count -gt 0) {
    # sdkmanager.bat splits ";" arguments on some shells; a package file is reliable.
    $packageFile = Join-Path $env:TEMP "stickerworld-sdk-packages.txt"
    $missing | Set-Content -Path $packageFile -Encoding ascii
    Write-Host "  installing: $($missing -join ', ') ..."
    & $sdkManager "--package_file=$packageFile"
    if ($LASTEXITCODE -ne 0) { throw "Failed to install SDK packages" }
    $missing | ForEach-Object { Write-Ok $_ }
}

Write-Step "Gradle wrapper"
if (Test-Path ".\gradlew.bat") {
    Write-Ok "gradlew present"
} else {
    Write-Warn2 "gradlew missing - project scaffold (M0) not created yet."
}

Write-Step "Summary"
Write-Host "JDK: $major"
Write-Host "SDK: $AndroidSdk"
Write-Host "NDK: $NdkVersion"
Write-Host "Next: .\scripts\build-debug.ps1"
