#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
exec ./gradlew --no-configuration-cache -PwtyAtmosphereMods=false -PpursuerLab \
    -x verifyPursuerAssets -x verifyPursuerV9Assets -x wtyUpdatePursuerAnimations \
    -x prepareWtyDarknessAudio pursuerAudioTest "$@"
