$ErrorActionPreference = "Stop"
$coreDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$outBin = Join-Path $coreDir "..\android\app\src\main\jniLibs\arm64-v8a\librekapnet.so"
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $outBin) | Out-Null

Push-Location $coreDir
try {
    $env:GOOS = "android"
    $env:GOARCH = "arm64"
    $env:CGO_ENABLED = "0"
    go build -ldflags="-s -w" -o $outBin ./cmd/rekapnet
    Write-Host "Built pure-Go Android binary: $outBin"
} finally {
    Pop-Location
}
