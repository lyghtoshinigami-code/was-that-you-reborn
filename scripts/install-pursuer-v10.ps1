param([string]$Source = (Join-Path $env:USERPROFILE 'Downloads/Pursuer_V10_Titan_assets.zip'))
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $root 'src/main/resources/assets/was-that-you'
$files = @('geo/entity/pursuer_v10.geo.json','animations/entity/pursuer_v10.animation.json','textures/entity/pursuer_v10.png','textures/entity/pursuer_v10_emissive.png')
$temp = Join-Path ([System.IO.Path]::GetTempPath()) ('wty-v10-' + [guid]::NewGuid().ToString('N'))
try {
    Expand-Archive -LiteralPath (Resolve-Path -LiteralPath $Source).Path -DestinationPath $temp
    foreach ($name in $files) {
        if (!(Test-Path -LiteralPath (Join-Path $temp $name) -PathType Leaf)) { throw "Asset V10 ausente: $name" }
    }
    $geo = Get-Content -LiteralPath (Join-Path $temp $files[0]) -Raw | ConvertFrom-Json
    $anim = Get-Content -LiteralPath (Join-Path $temp $files[1]) -Raw | ConvertFrom-Json
    $bones = @($geo.'minecraft:geometry'[0].bones | ForEach-Object { $_.name })
    if ($bones.Count -ne 61 -or @($anim.animations.PSObject.Properties).Count -ne 16 -or $anim.animations.'animation.pursuer.manifestation'.animation_length -ne 7.5 -or !$anim.animations.'animation.pursuer.attack_standing' -or !$anim.animations.'animation.pursuer.manifestation' -or !$anim.animations.'animation.pursuer.idle'.loop) { throw 'Pacote V10 incorreto.' }
    foreach ($clip in $anim.animations.PSObject.Properties) {
        foreach ($bone in $clip.Value.bones.PSObject.Properties.Name) {
            if ($bones -notcontains $bone) { throw "Osso inexistente: $bone" }
        }
    }
    foreach ($name in $files) {
        $output = Join-Path $dest $name
        New-Item -ItemType Directory -Path (Split-Path -Parent $output) -Force | Out-Null
        Copy-Item -LiteralPath (Join-Path $temp $name) -Destination $output -Force
    }
    $marker = Join-Path $dest 'pursuer/v10_titan.marker'
    New-Item -ItemType Directory -Path (Split-Path -Parent $marker) -Force | Out-Null
    Set-Content -LiteralPath $marker -Value 'V10 Titan 7.5 blocks 16 animations' -Encoding ASCII
    Write-Host '[WTY] V10 Titan instalado no terceiro slot. Original e V9.7 preservados.'
} finally {
    if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Recurse -Force }
}
