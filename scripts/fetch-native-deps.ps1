#requires -Version 5.1
<#
.SYNOPSIS
  Downloads libwebp and libopus into core/native/third_party and records SHA-256.
.NOTES
  Requires network access. Existing folders are kept unless -Force is used.
#>
[CmdletBinding()]
param(
    [string]$WebpVersion = "1.6.0",
    [string]$OpusVersion = "1.5.2",
    [string]$Dest = "core/native/third_party",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$tmp = Join-Path $env:TEMP "stickerworld-native"
New-Item -ItemType Directory -Force -Path $tmp | Out-Null

$deps = @(
    @{ Name = "libwebp"; Version = $WebpVersion; Url = "https://github.com/webmproject/libwebp/archive/refs/tags/v$WebpVersion.zip"; Folder = "libwebp-$WebpVersion"; Target = "libwebp" },
    @{ Name = "opus";    Version = $OpusVersion; Url = "https://github.com/xiph/opus/archive/refs/tags/v$OpusVersion.zip";        Folder = "opus-$OpusVersion";    Target = "opus" }
)

New-Item -ItemType Directory -Force -Path $Dest | Out-Null
$checksums = New-Object System.Collections.Generic.List[string]

foreach ($d in $deps) {
    $zipPath = Join-Path $tmp "$($d.Name)-$($d.Version).zip"
    Write-Host "==> downloading $($d.Name) $($d.Version)" -ForegroundColor Cyan
    Invoke-WebRequest -Uri $d.Url -OutFile $zipPath -UseBasicParsing

    $hash = (Get-FileHash -Path $zipPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $checksums.Add("$hash  $($d.Name)-$($d.Version).zip")
    Write-Host "    sha256=$hash"

    $expected = @{
        "libwebp-1.6.0.zip" = "7a89bb7a6a0c30b5c0f521c2673635381b4e7c916585f4a1f702d3b47f15d5e5"
        "opus-1.5.2.zip"    = "c26f6200778c844cf5211f0d2dbaafadce3f20e9e8efe7495e01aaa9987c5b13"
    }
    $zipName = "$($d.Name)-$($d.Version).zip"
    if ($expected.ContainsKey($zipName) -and $hash -ne $expected[$zipName]) {
        throw "SHA-256 mismatch for $zipName (expected $($expected[$zipName]), got $hash)"
    }

    $target = Join-Path $Dest $d.Target
    if ((Test-Path $target) -and -not $Force) {
        Write-Host "    already present - skipped (use -Force to update)" -ForegroundColor Yellow
        continue
    }

    $extract = Join-Path $tmp "$($d.Name)-extract"
    if (Test-Path $extract) { Remove-Item $extract -Recurse -Force }
    Expand-Archive -Path $zipPath -DestinationPath $extract -Force

    $src = Join-Path $extract $d.Folder
    if (-not (Test-Path $src)) { throw "Unexpected archive layout: $src" }

    if (Test-Path $target) { Remove-Item $target -Recurse -Force }
    Move-Item -Path $src -Destination $target
    Write-Host "    -> $target" -ForegroundColor Green
}

$checksumFile = Join-Path $Dest "CHECKSUMS.txt"
"# generated $(Get-Date -Format o)" | Out-File -FilePath $checksumFile -Encoding utf8
$checksums | Out-File -FilePath $checksumFile -Append -Encoding utf8

Write-Host ""
Write-Host "OK - review $checksumFile and pin the hashes in CI." -ForegroundColor Green
Write-Host "Next: add CMakeLists and finish core:native."
