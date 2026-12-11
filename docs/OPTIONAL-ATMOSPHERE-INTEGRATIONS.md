# Optional atmosphere integrations

Development runtime: Sound Physics Remastered 1.5.2 (beta) and LambDynamicLights 4.1.5, pinned to Fabric/Minecraft 1.21.1. No Sodium dependency added. Neither mod is embedded in the published Reborn jar. Run build/runClient normally; use -PwtyAtmosphereMods=false for baseline isolation. Existing standalone copies in run/mods should not be loaded twice.

Preserved constraints: sound physics handles positional occlusion/reverb; Reborn retains approved cue scheduling, positional origins, tension and existing volume logic. No second acoustic engine added. Dynamic light is visual only; server exposure, physical tolerance, repulsion and adaptation remain based on actual server light. Existing optional BLACKOUT/DEAD SILENCE masks retained, and emissive Pursuer eyes are not registered as light sources. No changes to THE VOICE or VOICE COPY.

Integration is not yet runtime-verified: check held torch in darkness, actual exposure (F8), both events with dynamic lights, positional creature footsteps behind walls, and no duplicate voice/acoustic processing. The optional LambDynamicLights mixin may not match every API/version; do not claim masking is guaranteed until tested. The selected sound version is beta. No new Reborn assets.
