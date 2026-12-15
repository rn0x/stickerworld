#requires -Version 5.1
<#
.SYNOPSIS
  Validates a .stkpack against the WhatsApp spec and the Sticker World format.
.EXAMPLE
  .\scripts\verify-pack.ps1 -Path .\sample.stkpack
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$Path,
    [switch]$AllowMissingChecksums
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
Add-Type -AssemblyName System.IO.Compression.FileSystem

$script:issues = New-Object System.Collections.Generic.List[string]
function Add-Issue([string]$text) { $script:issues.Add($text) }

function Get-Field {
    param($Object, [string]$Name)
    if ($null -eq $Object) { return $null }
    $p = $Object.PSObject.Properties[$Name]
    if ($null -eq $p) { return $null }
    return $p.Value
}

function Read-ZipText {
    param($Zip, [string]$Name, [int]$MaxBytes = 262144)
    $e = $Zip.GetEntry($Name)
    if (-not $e) { return $null }
    if ($e.Length -gt $MaxBytes) { Add-Issue "entry too large: $Name"; return $null }
    $s = $e.Open()
    try {
        $r = New-Object System.IO.StreamReader($s, [System.Text.Encoding]::UTF8)
        return $r.ReadToEnd()
    } finally { $s.Dispose() }
}

function Get-EntryBytes {
    param($Zip, [string]$Name, [int]$Count)
    $e = $Zip.GetEntry($Name)
    if (-not $e) { return $null }
    $s = $e.Open()
    try {
        $buf = New-Object byte[] $Count
        $read = $s.Read($buf, 0, $Count)
        if ($read -lt $Count) { return $null }
        return $buf
    } finally { $s.Dispose() }
}

function Get-WebpSize {
    param($Zip, [string]$Name)
    $buf = Get-EntryBytes -Zip $Zip -Name $Name -Count 30
    if (-not $buf) { return $null }
    $riff = [Text.Encoding]::ASCII.GetString($buf, 0, 4)
    $webp = [Text.Encoding]::ASCII.GetString($buf, 8, 4)
    if ($riff -ne "RIFF" -or $webp -ne "WEBP") { return $null }
    $chunk = [Text.Encoding]::ASCII.GetString($buf, 12, 4)
    if ($chunk -eq "VP8X") {
        $w = 1 + ([int]$buf[24] -bor ([int]$buf[25] -shl 8) -bor ([int]$buf[26] -shl 16))
        $h = 1 + ([int]$buf[27] -bor ([int]$buf[28] -shl 8) -bor ([int]$buf[29] -shl 16))
        return @($w, $h)
    }
    return $null
}

function Get-PngSize {
    param($Zip, [string]$Name)
    $buf = Get-EntryBytes -Zip $Zip -Name $Name -Count 24
    if (-not $buf) { return $null }
    if ($buf[0] -ne 0x89 -or $buf[1] -ne 0x50 -or $buf[2] -ne 0x4E -or $buf[3] -ne 0x47) { return $null }
    $w = ([int]$buf[16] -shl 24) -bor ([int]$buf[17] -shl 16) -bor ([int]$buf[18] -shl 8) -bor [int]$buf[19]
    $h = ([int]$buf[20] -shl 24) -bor ([int]$buf[21] -shl 16) -bor ([int]$buf[22] -shl 8) -bor [int]$buf[23]
    return @($w, $h)
}

function Get-EntrySha256 {
    param($Zip, [string]$Name)
    $e = $Zip.GetEntry($Name)
    if (-not $e) { return $null }
    $s = $e.Open()
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        $hash = $sha.ComputeHash($s)
        return ([BitConverter]::ToString($hash) -replace "-", "").ToLowerInvariant()
    } finally {
        $sha.Dispose()
        $s.Dispose()
    }
}

if (-not (Test-Path $Path)) { throw "File not found: $Path" }
$file = Get-Item $Path
Write-Host "==> $($file.FullName)" -ForegroundColor Cyan

if ($file.Length -gt 64MB) { Add-Issue "archive exceeds 64MB" }

$zip = [System.IO.Compression.ZipFile]::OpenRead($file.FullName)
try {
    if ($zip.Entries.Count -gt 200) { Add-Issue "more than 200 entries" }

    $total = [long]0
    $seen = @{}
    foreach ($e in $zip.Entries) {
        $n = $e.FullName
        $isDir = $n.EndsWith("/")
        if ($n -match "\.\." -or $n.StartsWith("/") -or $n.Contains([char]92) -or $n.Contains(":") -or $n -match "[\x00-\x1F]") {
            Add-Issue "unsafe entry name: $n"
        }
        if ($n.Length -gt 128) { Add-Issue "entry name too long: $n" }
        if ($n -notmatch "^[A-Za-z0-9_./-]+$") { Add-Issue "illegal characters: $n" }

        $key = $n.ToLowerInvariant()
        if ($seen.ContainsKey($key)) { Add-Issue "duplicate entry: $n" } else { $seen[$key] = $true }

        if ($isDir) { continue }
        $total += $e.Length
        if ($e.Length -gt 4MB) { Add-Issue "entry larger than 4MB: $n" }
        if ($e.CompressedLength -gt 0 -and $e.Length -gt 1MB) {
            $ratio = $e.Length / $e.CompressedLength
            if ($ratio -gt 100) { Add-Issue "compression ratio over 100:1: $n" }
        }
    }
    if ($total -gt 128MB) { Add-Issue "uncompressed size exceeds 128MB" }

    $manifestText = Read-ZipText -Zip $zip -Name "manifest.json"
    if (-not $manifestText) {
        Add-Issue "manifest.json is missing"
    } else {
        try { $m = $manifestText | ConvertFrom-Json }
        catch { Add-Issue "manifest.json is not valid JSON"; $m = $null }

        if ($m) {
            $format = Get-Field $m "format"
            $formatVersion = Get-Field $m "formatVersion"
            if ($format -ne "stickerworld.pack") { Add-Issue "wrong format: $format" }
            if ($null -ne $formatVersion -and [int]$formatVersion -ne 1) { Add-Issue "unsupported formatVersion: $formatVersion" }

            foreach ($f in @("id", "identifier", "name", "publisher", "animated", "createdAt", "tray", "stickers")) {
                if ($null -eq (Get-Field $m $f)) { Add-Issue "missing field: $f" }
            }

            $animated = [bool](Get-Field $m "animated")
            $list = Get-Field $m "stickers"
            if ($null -eq $list) { $list = @() } else { $list = @($list) }
            if ($list.Count -lt 3 -or $list.Count -gt 30) { Add-Issue "sticker count $($list.Count) outside 3..30" }

            $maxBytes = if ($animated) { 500KB } else { 100KB }
            foreach ($s in $list) {
                $file = [string](Get-Field $s "file")
                if (-not $file) { Add-Issue "sticker without a file"; continue }
                $entry = $zip.GetEntry($file)
                if (-not $entry) { Add-Issue "missing sticker file: $file"; continue }
                if ($entry.Length -gt $maxBytes) { Add-Issue "sticker over budget: $file ($($entry.Length) bytes)" }

                $bytes = Get-Field $s "bytes"
                if ($null -ne $bytes -and [int]$bytes -ne $entry.Length) { Add-Issue "manifest bytes mismatch: $file" }

                $w = Get-Field $s "width"
                $h = Get-Field $s "height"
                if ($null -ne $w -and [int]$w -ne 512) { Add-Issue "manifest width is not 512: $file" }
                if ($null -ne $h -and [int]$h -ne 512) { Add-Issue "manifest height is not 512: $file" }

                $size = Get-WebpSize -Zip $zip -Name $file
                if ($size -and ($size[0] -ne 512 -or $size[1] -ne 512)) {
                    Add-Issue "actual WebP size $($size[0])x$($size[1]): $file"
                }

                $sound = [string](Get-Field $s "sound")
                if ($sound) {
                    $se = $zip.GetEntry($sound)
                    if (-not $se) { Add-Issue "missing sound: $sound" }
                    else {
                        if ($se.Length -gt 1MB) { Add-Issue "sound over 1MB: $sound" }
                        if ($sound -notmatch "\.(opus|m4a)$") { Add-Issue "unsupported sound extension: $sound" }
                        $dur = Get-Field $s "durationMs"
                        if ($null -ne $dur -and [int]$dur -gt 10000) { Add-Issue "sound over 10s: $sound" }
                    }
                }
            }

            $tray = [string](Get-Field $m "tray")
            if ($tray) {
                $te = $zip.GetEntry($tray)
                if (-not $te) { Add-Issue "missing tray icon: $tray" }
                else {
                    if ($te.Length -gt 50KB) { Add-Issue "tray icon over 50KB" }
                    $ts = Get-PngSize -Zip $zip -Name $tray
                    if (-not $ts) { Add-Issue "tray icon is not a valid PNG" }
                    elseif ($ts[0] -ne 96 -or $ts[1] -ne 96) { Add-Issue "tray icon is $($ts[0])x$($ts[1]), expected 96x96" }
                }
            }
        }
    }

    $checksumsText = Read-ZipText -Zip $zip -Name "checksums.sha256"
    if (-not $checksumsText) {
        if (-not $AllowMissingChecksums) { Add-Issue "checksums.sha256 is missing" }
    } else {
        foreach ($line in ($checksumsText -split "`r?`n")) {
            if (-not $line.Trim()) { continue }
            if ($line -notmatch "^([0-9a-fA-F]{64})\s+(.+)$") { Add-Issue "malformed checksum line"; continue }
            $expected = $Matches[1].ToLowerInvariant()
            $name = $Matches[2].Trim()
            $actual = Get-EntrySha256 -Zip $zip -Name $name
            if (-not $actual) { Add-Issue "checksum for missing entry: $name" }
            elseif ($actual -ne $expected) { Add-Issue "checksum mismatch: $name" }
        }
    }
}
finally {
    $zip.Dispose()
}

Write-Host ""
if ($script:issues.Count -eq 0) {
    Write-Host "PASS - pack is compliant." -ForegroundColor Green
    exit 0
}

Write-Host "FAIL - $($script:issues.Count) issue(s):" -ForegroundColor Red
$script:issues | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
exit 1
