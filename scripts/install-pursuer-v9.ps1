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
        # Prefer the new archive over extracted or zipped older V9 assets.
        $zip = Get-ChildItem -LiteralPath $resolved -Recurse -File -Filter 'Pursuer_V9.7*.zip' |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($zip) { $resolved = $zip.FullName }
        else {
            foreach ($candidate in @(Get-ChildItem -LiteralPath $resolved -Recurse -File -Filter 'pursuer.animation.json')) {
                $anim = Get-Content -LiteralPath $candidate.FullName -Raw | ConvertFrom-Json
                if ($anim.animations.'animation.pursuer.roar'.animation_length -ne 3.6 -or !$anim.animations.'animation.pursuer.stand_up' -or !$anim.animations.'animation.pursuer.stand_idle' -or !$anim.animations.'animation.pursuer.stand_down') { continue }
                $ok = $true
                foreach ($name in $map.Keys) {
                    if (!(Test-Path -LiteralPath (Join-Path $candidate.DirectoryName $name) -PathType Leaf)) { $ok = $false; break }
                }
                if ($ok) { $folder = $candidate.DirectoryName; break }
            }
            if (!$folder) { throw 'Pacote V9.7 nao encontrado. Informe o ZIP Pursuer_V9.7_Upright diretamente.' }
        }
    }
    if (!$folder) {
        $temp = Join-Path ([System.IO.Path]::GetTempPath()) ('wty-v9-' + [guid]::NewGuid().ToString('N'))
        Expand-Archive -LiteralPath $resolved -DestinationPath $temp
        $folder = $temp
    }
    foreach ($name in $map.Keys) {
        if (!(Test-Path -LiteralPath (Join-Path $folder $name) -PathType Leaf)) { throw "Asset ausente: $name" }
    }
    $geometry = Get-Content -LiteralPath (Join-Path $folder 'pursuer.geo.json') -Raw | ConvertFrom-Json
    $animation = Get-Content -LiteralPath (Join-Path $folder 'pursuer.animation.json') -Raw | ConvertFrom-Json
    if (!$geometry.'minecraft:geometry' -or !$animation.animations.'animation.pursuer.true_darkness_stalk' -or $animation.animations.'animation.pursuer.roar'.animation_length -ne 3.6 -or !$animation.animations.'animation.pursuer.stand_up' -or !$animation.animations.'animation.pursuer.stand_idle' -or !$animation.animations.'animation.pursuer.stand_down') {
        throw 'O pacote nao corresponde ao V9.7 Upright com as tres animacoes de postura ereta.'
    }
    foreach ($name in $map.Keys) {
        $output = Join-Path $dest $map[$name]
        New-Item -ItemType Directory -Path (Split-Path -Parent $output) -Force | Out-Null
        Copy-Item -LiteralPath (Join-Path $folder $name) -Destination $output -Force
    }
    $marker = Join-Path $dest 'pursuer/v9_7.marker'
    New-Item -ItemType Directory -Path (Split-Path -Parent $marker) -Force | Out-Null
    Set-Content -LiteralPath $marker -Value 'V9.7 Upright' -Encoding ASCII
    Write-Host '[WTY] V9.7 instalado no slot V9. Modelo original preservado.'
} finally {
    if ($temp -and (Test-Path -LiteralPath $temp)) { Remove-Item -LiteralPath $temp -Recurse -Force }
}
