#requires -Version 5.1
<#
.SYNOPSIS
  Builds the debug variant.
#>
[CmdletBinding()]
param(
    [string]$Task = ":app:assembleDebug",
    [switch]$Stacktrace
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

if (-not (Test-Path ".\gradlew.bat")) {
    throw "gradlew not found. Run bootstrap and create the Gradle scaffold (M0)."
}

$argsList = @($Task)
if ($Stacktrace) { $argsList += "--stacktrace" }

Write-Host "==> .\gradlew.bat $($argsList -join ' ')" -ForegroundColor Cyan
& .\gradlew.bat @argsList
if ($LASTEXITCODE -ne 0) { throw "Build failed (exit $LASTEXITCODE)" }

Write-Host "OK - APK: app\build\outputs\apk\debug\app-debug.apk" -ForegroundColor Green
