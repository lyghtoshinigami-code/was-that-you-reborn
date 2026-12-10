# THE DARKNESS — atmospheric pass
- New terrain fog: normal open-sky day; smooth onset at dusk and recession at dawn; stronger fog after prolonged exposure. Lit areas moderate ambient fog.
- The cave lightmap balance from the preceding commit is unchanged.
- Progressive edge warnings are perceptible earlier; full mode has a very mild slow pulse after 30 seconds. Reduced mode does not pulse; off disables visual changes.
- Keeps vanilla underwater/lava/powder snow/thick biome fog and near fog. Does not modify sky colors, sounds, or actual light levels.
- The 1200-tick server threshold and recovery rules remain unchanged.
- Three rule tests added. Check in-world at /time set day, /time set 12500, /time set midnight and /time set 23000; test cave with/without torch, reduced/off, and underwater. Shader compatibility not yet validated.
- Still pending: actual entity, variable physical/audio presence, LIGHT REVEAL, NIGHT PRESSURE, final scene, environmental audio and SELF ECHO (audio agent).
