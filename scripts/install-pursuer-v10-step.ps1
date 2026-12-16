param([string]$Path)
$ErrorActionPreference = 'Stop'
$expected = '0b67cc5c0f03eed44b3b64e3ef1fe1a6d18cca99fca545cc9ea86e2a9878f601'
$root = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $root 'src/main/resources/assets/was-that-you/sounds/darkness/pursuer/v10/stone_step_01.ogg'
if (-not $Path) {
    $candidates = @()
    $downloads = Join-Path $HOME 'Downloads'
    foreach ($folder in @($downloads, $root)) {
        if (Test-Path -LiteralPath $folder) {
            $candidates += Get-ChildItem -LiteralPath $folder -File -Filter 'Pursuer_V10_Stone_Step_01*.ogg'
        }
    }
    $source = $candidates | Where-Object { (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash -eq $expected } | Select-Object -First 1
    if ($source) { $Path = $source.FullName }
}
if (-not $Path) {
    if ((Test-Path -LiteralPath $dest) -and ((Get-FileHash -LiteralPath $dest -Algorithm SHA256).Hash -eq $expected)) {
        Write-Host 'V10 stone step already installed.'
        exit 0
    }
    throw 'Download Pursuer_V10_Stone_Step_01.ogg, or pass -Path with the exact audio location.'
}
if ((Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash -ne $expected) { throw 'Audio SHA256 does not match the supplied original.' }
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $dest) | Out-Null
if ((Resolve-Path -LiteralPath $Path).Path -ne $dest) { Copy-Item -LiteralPath $Path -Destination $dest -Force }
Write-Host "Installed V10 stone step: $dest"
