#requires -Version 5.1
<#
.SYNOPSIS
  Runs all quality gates: ktlint + detekt + lint + unit tests.
#>
[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

if (-not (Test-Path ".\gradlew.bat")) { throw "gradlew not found (M0)." }

$tasks = @(
    "ktlintCheck",
    "detekt",
    "lintDebug",
    "test"
)

$failed = New-Object System.Collections.Generic.List[string]

foreach ($task in $tasks) {
    Write-Host "==> $task" -ForegroundColor Cyan
    # Gradle writes warnings to stderr; PowerShell 5.1 would turn those into a
    # terminating NativeCommandError while ErrorActionPreference is Stop.
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    & .\gradlew.bat $task 2>&1 | ForEach-Object { Write-Host $_ }
    $exitCode = $LASTEXITCODE
    $ErrorActionPreference = $previous
    if ($exitCode -ne 0) { $failed.Add($task) }
}

Write-Host ""
if ($failed.Count -eq 0) {
    Write-Host "PASS - all checks succeeded." -ForegroundColor Green
    exit 0
}

Write-Host "FAIL - failed tasks:" -ForegroundColor Red
$failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
exit 1
