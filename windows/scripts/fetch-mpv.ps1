param(
    [string]$OutDir = "$PSScriptRoot\..\src-tauri\libs",
    [string]$PinnedTag = $env:MPV_PINNED_TAG,
    [string]$ExpectedSha256 = $env:MPV_EXPECTED_SHA256
)

$ErrorActionPreference = "Stop"
$MinDllBytes = 1024000
New-Item -ItemType Directory -Force $OutDir | Out-Null
$TargetDll = Join-Path $OutDir "mpv-2.dll"

if (Test-Path $TargetDll) {
    $ExistingSize = (Get-Item $TargetDll).Length
    if ($ExistingSize -gt $MinDllBytes) {
        Write-Host "libmpv already present at $TargetDll ($ExistingSize bytes)"
        exit 0
    }
    Write-Warning "Existing $TargetDll is invalid/placeholder ($ExistingSize bytes <= $MinDllBytes). Removing and re-downloading..."
    Remove-Item -Force $TargetDll
}

if ($PinnedTag) {
    if ($PinnedTag -notmatch '^[0-9A-Za-z._-]+$') {
        throw "Invalid PinnedTag '$PinnedTag'. Only alphanumeric characters, dot, underscore, and hyphen are allowed."
    }
    $ReleaseUri = "https://api.github.com/repos/shinchiro/mpv-winbuild-cmake/releases/tags/$PinnedTag"
    Write-Host "Fetching pinned shinchiro/mpv-winbuild-cmake release tag: $PinnedTag"
} else {
    $ReleaseUri = "https://api.github.com/repos/shinchiro/mpv-winbuild-cmake/releases/latest"
    Write-Warning "MPV_PINNED_TAG / -PinnedTag not set; fetching unpinned releases/latest from shinchiro/mpv-winbuild-cmake."
}

$Release = Invoke-RestMethod -Uri $ReleaseUri -Headers @{ "User-Agent" = "BYNGE-Build" }
$Asset = $Release.assets | Where-Object {
    $_.name -match '^mpv-dev-x86_64-\d{8}-git-.*\.7z$' -and $_.name -notlike '*-v3-*'
} | Select-Object -First 1

if (-not $Asset) {
    throw "Could not find mpv-dev-x86_64-*.7z asset in shinchiro/mpv-winbuild-cmake release ($ReleaseUri)"
}

if ($ExpectedSha256) {
    $ExpectedSha256 = $ExpectedSha256.Trim().ToLowerInvariant()
    if ($ExpectedSha256 -notmatch '^[0-9a-f]{64}$') {
        throw "Invalid ExpectedSha256 '$ExpectedSha256'. Must be a 64-character hex SHA-256 digest."
    }
}

$ArchivePath = Join-Path $OutDir $Asset.name
$ExtractDir = Join-Path $OutDir "_extract"

try {
    Write-Host "Downloading $($Asset.name)..."
    Invoke-WebRequest -Uri $Asset.browser_download_url -OutFile $ArchivePath

    $ApiHash = $null
    if ($Asset.digest -and $Asset.digest.StartsWith("sha256:")) {
        $ApiHash = $Asset.digest.Substring(7).ToLowerInvariant()
    }

    if ($ExpectedSha256) {
        if ($ApiHash -and $ApiHash -ne $ExpectedSha256) {
            throw "GitHub API SHA256 digest ($ApiHash) does not match pinned ExpectedSha256 ($ExpectedSha256) for $($Asset.name)"
        }
        $DigestToVerify = $ExpectedSha256
    } elseif ($ApiHash) {
        $DigestToVerify = $ApiHash
    } else {
        throw "Missing SHA256 digest metadata from GitHub release asset $($Asset.name) and no -ExpectedSha256 was provided"
    }

    $ActualHash = (Get-FileHash $ArchivePath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($ActualHash -ne $DigestToVerify) {
        throw "SHA256 mismatch for $($Asset.name): expected $DigestToVerify, got $ActualHash"
    }
    Write-Host "Verified SHA256: $ActualHash"

    Remove-Item -Recurse -Force $ExtractDir -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force $ExtractDir | Out-Null

    & 7z x $ArchivePath "-o$ExtractDir" -y | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "7z extraction failed with exit code $LASTEXITCODE"
    }

    $FoundDll = Get-ChildItem -Recurse -File $ExtractDir | Where-Object { $_.Name -in @("libmpv-2.dll", "mpv-2.dll") } | Select-Object -First 1
    if (-not $FoundDll) {
        throw "libmpv-2.dll / mpv-2.dll not found inside $($Asset.name)"
    }

    Copy-Item $FoundDll.FullName $TargetDll -Force
    $FinalSize = (Get-Item $TargetDll).Length
    if ($FinalSize -le $MinDllBytes) {
        Remove-Item -Force $TargetDll -ErrorAction SilentlyContinue
        throw "Extracted mpv-2.dll is unexpectedly small ($FinalSize bytes <= $MinDllBytes)."
    }

    Write-Host "Prepared libmpv at $TargetDll ($FinalSize bytes)"
} finally {
    Remove-Item -Recurse -Force $ExtractDir -ErrorAction SilentlyContinue
    Remove-Item -Force $ArchivePath -ErrorAction SilentlyContinue
}
