#requires -Version 5.1
<#
.SYNOPSIS
  Builds a signed production AAB and runs the gates Play checks before upload.
.DESCRIPTION
  Verifies the upload key, the live AdMob ids, the release signature and the
  16 KB page alignment, then copies the bundle and the R8 mapping into
  release\<versionName>-<versionCode>\.
.PARAMETER SkipBuild
  Reuse the AAB already in app\build\outputs\bundle\release.
#>
[CmdletBinding()]
param([switch]$SkipBuild)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

if (-not (Test-Path ".\gradlew.bat")) { throw "gradlew not found." }

$failed = New-Object System.Collections.Generic.List[string]
$warned = New-Object System.Collections.Generic.List[string]

function Add-Fail([string]$message) {
    $script:failed.Add($message)
    Write-Host "  FAIL $message" -ForegroundColor Red
}

function Add-Warn([string]$message) {
    $script:warned.Add($message)
    Write-Host "  WARN $message" -ForegroundColor Yellow
}

function Add-Ok([string]$message) {
    Write-Host "  ok   $message" -ForegroundColor Green
}

# ---- read the release configuration straight from the build script -----------

$gradlePath = ".\app\build.gradle.kts"
$gradle = Get-Content $gradlePath -Raw

function Get-Value([string]$pattern) {
    $match = [regex]::Match($gradle, $pattern)
    if (-not $match.Success) { return "" }
    return $match.Groups[1].Value
}

$appId = Get-Value 'val appId\s*=\s*"([^"]+)"'
$versionCode = Get-Value 'versionCode\s*=\s*(\d+)'
$versionName = Get-Value 'versionName\s*=\s*"([^"]+)"'
$admobAppId = Get-Value 'manifestPlaceholders\["admobAppId"\]\s*=\s*"([^"]+)"'
$liveBanner = Get-Value 'val liveBannerUnit\s*=\s*"([^"]*)"'
$liveInterstitial = Get-Value 'val liveInterstitialUnit\s*=\s*"([^"]*)"'

Write-Host "==> identity" -ForegroundColor Cyan
if ($appId -eq "com.rn0x.stickerworld") { Add-Ok "applicationId $appId" } else { Add-Fail "applicationId is '$appId'" }
if ([int]$versionCode -ge 1) { Add-Ok "versionCode $versionCode / $versionName" } else { Add-Fail "versionCode missing" }

# ---- upload key -------------------------------------------------------------

Write-Host "==> upload key" -ForegroundColor Cyan
$propsPath = if ($env:STICKERWORLD_KEYSTORE) { $env:STICKERWORLD_KEYSTORE } else { Join-Path $env:USERPROFILE ".stickerworld-keys\keystore.properties" }
$keyOk = $false
if (Test-Path $propsPath) {
    $props = @{}
    foreach ($line in Get-Content $propsPath) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $parts = $line.Split("=", 2)
        $props[$parts[0].Trim()] = $parts[1].Trim()
    }
    if ($props.ContainsKey("storeFile") -and (Test-Path $props["storeFile"])) {
        $keyOk = $true
        Add-Ok "keystore $($props["storeFile"])"
        if ($props["storeFile"].StartsWith((Get-Location).Path)) {
            Add-Warn "keystore sits inside the project folder - move it outside and back it up"
        }
    } else {
        Add-Fail "storeFile in $propsPath points at a missing file"
    }
    foreach ($key in @("storePassword", "keyAlias", "keyPassword")) {
        if (-not $props.ContainsKey($key) -or [string]::IsNullOrWhiteSpace($props[$key])) { Add-Fail "$key missing in keystore.properties" }
    }
} else {
    Add-Fail "no keystore.properties at $propsPath - release would be unsigned"
}

# ---- AdMob ----------------------------------------------------------------

Write-Host "==> AdMob" -ForegroundColor Cyan
if ($admobAppId -match '^ca-app-pub-\d+~\d+$') { Add-Ok "app id $admobAppId" } else { Add-Fail "admobAppId '$admobAppId' is malformed" }
foreach ($pair in @(@("banner", $liveBanner), @("interstitial", $liveInterstitial))) {
    $name = $pair[0]
    $value = $pair[1]
    if ($value -match '^ca-app-pub-\d+/\d+$') {
        Add-Ok "$name unit $value"
    } else {
        Add-Fail "$name unit is empty - release would serve Google test ads and earn nothing"
    }
}

# ---- build ----------------------------------------------------------------

$bundleDir = ".\app\build\outputs\bundle\release"
$aab = Join-Path $bundleDir "app-release.aab"

if ($SkipBuild) {
    Write-Host "==> build (skipped)" -ForegroundColor Cyan
} else {
    Write-Host "==> :app:bundleRelease" -ForegroundColor Cyan
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    & .\gradlew.bat :app:bundleRelease --console=plain 2>&1 | ForEach-Object { Write-Host $_ }
    $exitCode = $LASTEXITCODE
    $ErrorActionPreference = $previous
    if ($exitCode -ne 0) { Add-Fail "bundleRelease failed" }
}

if (-not (Test-Path $aab)) {
    Add-Fail "no AAB at $aab"
} else {
    $sizeMb = [math]::Round((Get-Item $aab).Length / 1MB, 2)
    Add-Ok "AAB $sizeMb MB"
}

# ---- signature -------------------------------------------------------------

Write-Host "==> signature" -ForegroundColor Cyan
if ($keyOk -and (Test-Path $aab)) {
    $jarsigner = Join-Path $env:JAVA_HOME "bin\jarsigner.exe"
    if (-not (Test-Path $jarsigner)) { $jarsigner = "jarsigner" }
    $verify = & $jarsigner -verify $aab 2>&1
    if ($LASTEXITCODE -eq 0) { Add-Ok "bundle is signed and verifies" } else { Add-Fail "jarsigner: $($verify -join ' ')" }
}

# ---- 16 KB page size -------------------------------------------------------

Write-Host "==> 16 KB pages" -ForegroundColor Cyan
$readelf = Get-ChildItem -Recurse -Filter "llvm-readelf.exe" "C:\Android\sdk\ndk" -ErrorAction SilentlyContinue |
    Sort-Object FullName -Descending |
    Select-Object -First 1
if (-not $readelf) {
    Add-Warn "llvm-readelf not found under C:\Android\sdk\ndk - align check skipped"
} elseif (Test-Path $aab) {
    $readelfPath = $readelf.FullName
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $temp = Join-Path $env:TEMP ("stickerworld-aab-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Path $temp | Out-Null
    $zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path $aab))
    try {
        $libs = $zip.Entries | Where-Object { $_.FullName -like "base/lib/*/*.so" }
        if (-not $libs) { Add-Fail "no native libraries in the bundle" }
        foreach ($entry in $libs) {
            $dest = Join-Path $temp $entry.Name
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $dest, $true)
            $aligns = & $readelfPath -l $dest 2>$null |
                Select-String "^\s*LOAD" |
                ForEach-Object { ($_.Line -split '\s+')[-1] }
            $bad = @($aligns | Where-Object { [Convert]::ToInt64($_, 16) -lt 0x4000 })
            if ($bad.Count -eq 0) {
                Add-Ok "$($entry.Name) aligned to 0x4000"
            } else {
                Add-Fail "$($entry.Name) has LOAD segments below 16 KB ($($bad -join ', '))"
            }
        }
    } finally {
        $zip.Dispose()
        Remove-Item -Recurse -Force $temp -ErrorAction SilentlyContinue
    }
}

# ---- artifacts -------------------------------------------------------------

Write-Host "==> artifacts" -ForegroundColor Cyan
$mapping = ".\app\build\outputs\mapping\release\mapping.txt"
if (Test-Path $mapping) { Add-Ok "mapping.txt" } else { Add-Warn "mapping.txt missing - cannot deobfuscate crashes" }

if ($failed.Count -eq 0) {
    $outDir = ".\release\$versionName-$versionCode"
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null
    Copy-Item $aab (Join-Path $outDir "stickerworld-$versionName-$versionCode.aab") -Force
    if (Test-Path $mapping) { Copy-Item $mapping (Join-Path $outDir "mapping.txt") -Force }
    $hash = (Get-FileHash $aab -Algorithm SHA256).Hash.ToLower()
    "$hash  stickerworld-$versionName-$versionCode.aab" | Set-Content (Join-Path $outDir "sha256.txt") -Encoding ASCII
    Add-Ok "copied to $outDir"
    Add-Ok "sha256 $hash"
}

Write-Host ""
if ($failed.Count -eq 0) {
    Write-Host "PASS - bundle is ready for the Play Console." -ForegroundColor Green
    if ($warned.Count -gt 0) { Write-Host "$($warned.Count) warning(s) above." -ForegroundColor Yellow }
    exit 0
}

Write-Host "FAIL - fix these first:" -ForegroundColor Red
$failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
exit 1
