param([Parameter(Mandatory=$true)][string]$Source)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $root 'src/main/resources/assets/was-that-you'
$map = [ordered]@{
    'pursuer.geo.json' = 'geo/entity/pursuer_v9.geo.json'
    'pursuer.animation.json' = 'animations/entity/pursuer_v9.animation.json'
    'pursuer_texture.png' = 'textures/entity/pursuer_v9.png'
    'pursuer_emissive.png' = 'textures/entity/pursuer_v9_emissive.png'
}
$resolved = (Resolve-Path -LiteralPath $Source).Path
$temp = $null
try {
    $folder = $null
    if (Test-Path -LiteralPath $resolved -PathType Container) {
        $candidates = @(Get-ChildItem -LiteralPath $resolved -Recurse -File -Filter 'pursuer.geo.json')
        foreach ($candidate in $candidates) {
            $ok = $true
            foreach ($name in $map.Keys) {
                if (!(Test-Path -LiteralPath (Join-Path $candidate.DirectoryName $name) -PathType Leaf)) { $ok = $false; break }
            }
            if ($ok) { $folder = $candidate.DirectoryName; break }
        }
        if (!$folder) {
            $zip = Get-ChildItem -LiteralPath $resolved -Recurse -File -Filter 'Pursuer_V9*.zip' |
                Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if (!$zip) { throw 'Nenhum pacote Pursuer V9 encontrado. Informe o ZIP original diretamente.' }
            $resolved = $zip.FullName
        }
    }
    if (!$folder) {
        $temp = Join-Path ([System.IO.Path]::GetTempPath()) ('wty-v9-' + [guid]::NewGuid().ToString('N'))
        Expand-Archive -LiteralPath $resolved -DestinationPath $temp
        $folder = $temp
    }
    foreach ($name in $map.Keys) {
        $inputPath = Join-Path $folder $name
        if (!(Test-Path -LiteralPath $inputPath -PathType Leaf)) { throw "Asset ausente: $name" }
    }
    $geometry = Get-Content -LiteralPath (Join-Path $folder 'pursuer.geo.json') -Raw | ConvertFrom-Json
    $animation = Get-Content -LiteralPath (Join-Path $folder 'pursuer.animation.json') -Raw | ConvertFrom-Json
    if (!$geometry.'minecraft:geometry' -or !$animation.animations.'animation.pursuer.true_darkness_stalk') {
        throw 'O pacote nao corresponde ao V9.3 esperado.'
    }
    foreach ($name in $map.Keys) {
        $output = Join-Path $dest $map[$name]
        New-Item -ItemType Directory -Path (Split-Path -Parent $output) -Force | Out-Null
        Copy-Item -LiteralPath (Join-Path $folder $name) -Destination $output -Force
    }
    Write-Host '[WTY] V9.3 instalado separadamente. Modelo original preservado.'
} finally {
    if ($temp -and (Test-Path -LiteralPath $temp)) { Remove-Item -LiteralPath $temp -Recurse -Force }
}
