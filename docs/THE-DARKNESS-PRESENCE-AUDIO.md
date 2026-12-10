# DARK TERROR — presence cues
The existing 800-tick sequence now guarantees heavy footsteps, breath-like nonverbal effects and low creature growls, using vanilla sound event aliases as placeholders. Heavy footsteps originate near the ground; breath and growl are closer. A separate nearby presence cue occurs at tick 740 (37 seconds at 20 TPS), before the 39.5s hush and 40s impact. Other shuffled sounds, tension layers, world attenuation and heartbeat remain. These are local effects, not a spawned entity. All are cleared by the existing light recovery or hush logic.

## Future original audio
Replace the new four aliases with original nonverbal effects. For the narrative line "Eu vou ser você", use a separately authored and voluntarily recorded fictional entity voice, with permission for use in the mod; do not require recordings or imitation of other players. Keep the line optional; reserve space around the final sequence and use the nonverbal presence fallback if no approved clip is available. The THE VOICE branch is owned by the parallel agent; no voice runtime or recording code is modified here. No speech asset is included in this commit.

## Validation
Check variation, cue audibility, positional distance, bounded gain, light recovery, sound controls and the unchanged 40-second ending. Tests updated for guaranteed cue categories and spacing. Full build and in-game audio validation are still required.
