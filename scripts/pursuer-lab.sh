#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# No production jar is created. Do not import or replace any external art or audio.
exec ./gradlew --no-configuration-cache -PwtyAtmosphereMods=false -PpursuerLab \
    -x verifyPursuerAssets -x verifyPursuerV9Assets -x wtyUpdatePursuerAnimations \
    -x prepareWtyDarknessAudio runPursuerLab "$@"
