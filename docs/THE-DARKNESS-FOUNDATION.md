# FOUNDATION — THE DARKNESS / initial playable implementation

Base: the-voice-phase-2-stabilization at 32c06b12de051a2429ee682a403fa65aefeefed8. No voice source files modified.

## Implemented
- Server-side exposure per player, active from day 1 in the Overworld; 1,200 consecutive server ticks (60 seconds at 20 TPS). Real block and sky light sampled at feet and eyes. Any positive block-light level or effective natural sky light resets exposure.
- Daylight curve: full until tick 11000, smoothly fades until 14000, zero until 22000, gradually returns by 24000. Underground zero sky/block light remains dangerous during the day.
- Survival/adventure only; creative, spectator, sleeping and dead characters exempt. Logout, server restart, and dimension changes reset exposure. Other dimensions not yet included.
- Game-character death at threshold using vanilla kill; no custom animation or damage message yet. Armor, shield and night vision do not alter the exposure calculation.
- Client lightmap cap preserves local block-light hue and limits vanilla gamma/night vision in full mode; sheltered surfaces receive a modest 6.5% maximum ambient lift at zero skylight, blending to zero at skylight 4, and a gentler local block-light curve. Emissive assets, sky, other renderer mods and shaders are not validated.
- Server-to-client state sync; non-flashing graduated edge warning, no visible timer in ordinary play.
- Client config: config/wty-darkness-client.properties, visualMode=full|reduced|off. Restart client to apply. Visual settings do not change gameplay.
- Operator-only /wtydark status prints current exposure ticks and stage. No audio changes.

## Tests
Four JUnit tests cover pure rules. Full Gradle compilation and Minecraft integration not run in the development environment. Both client and server should use this mod for correct visual feedback; servers can enforce the mechanic on players without its client. Lag slows gameplay ticks relative to real time.

## Manual validation
1. Use a disposable survival test world with cheats. Run /time set day, stand outside, confirm zero exposure with /wtydark status.
2. Enter an unlit enclosed room or cave. Confirm exposure increases; restore a torch before the threshold and confirm immediate reset.
3. /time set midnight, compare outdoor darkness to torch-lit surfaces, adjust vanilla brightness and test night vision. In full mode open-sky zero-light terrain should remain black at midnight; sheltered surfaces should be faintly visible. The visual lift does not change the exposure counter.
4. In disposable world with no important items, verify game death after 1200 consecutive dark ticks.
5. Verify creative/spectator/sleeping exemptions, dimension change, reconnect, and two-player independent counters.
6. Confirm visual warning fades after restoring light and reduced/off modes work.
7. Compare transition times around sunset and sunrise. Verify shaders separately.

## Pending
Actual entity and its final attack scene, variable physical/sound manifestations, LIGHT REVEAL, NIGHT PRESSURE, custom sky/fog and weather tuning, progression/event integration. Sound Physics and Self Echo are reserved for the audio agent. No automatic voice integration.
