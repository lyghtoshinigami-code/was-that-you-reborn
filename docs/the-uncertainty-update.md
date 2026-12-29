# The Uncertainty Update — DREAD
     
Target: Minecraft 1.21.1 / Fabric, based on other-psychological-overhaul.
     
- One optional ambient event clock per overworld (SavedData `wty_dread`); its next opportunity and two most recent event/cue kinds survive saving and reopening. No HUD, external service, or microphone required.
- False Presence: one quiet positional cue at a loaded nearby walkable origin behind/beside the player. Place/door/tool/terrain/animal noises usually; rare breath or chain. No cue repeats either of the two latest sounds. No new entity or changed block.
- Environmental anomalies: occasional nearby abandoned bench/camp, torch, partial leafy trunk, or a quietly closed existing unpowered wooden door near the player's respawn point (day 3+). Never open a door automatically. Automatic stone removal disabled; traces use loaded blocks, hidden locations and conservative construction/bed exclusions. Vanilla cannot perfectly distinguish previously placed logs from natural trees.
- Peripheral Presence: automatic watcher only, day 2+, ~24–38 blocks, 20–45 ticks maximum. Existing client-side render latch and direct-glance server removal prevent a second look; no work, attack, sound or chase from the scene.
- False Safety: after a successful optional event, 80–200 seconds normally, sometimes 4–10 minutes or 1–3 in-game days of active game time. Failed candidate retries after 20–50 seconds without fallback events. Optional Night Stalker and dim hunts are also paced by DREAD; existing darkness-triggered encounters, Blackout and direct combat remain independent and take priority.
- Only one optional event at a time across players. The physical encounter slot preempts an apparition; the scheduler waits at least 90 seconds after occupation. Existing explicit voice preview commands and lethal darkness cues are not governed by this ambient-only update.
     
## Playtest
     
Use a copied save, with cheats/operator rights:
     
- `/wtydark status` or `/wtypresence manifestations`: shows DREAD next opportunity and last event.
- `/wtypresence dread audio`: manual single sound (requires a compatible client and safe nearby floor).
- `/wtypresence trace builder`, `trace explorer`, `trace logger`, `trace door`: isolated environmental tests; door needs a respawn bed and a hidden open wooden door.
- `/wtypresence manifestation watcher`: peripheral-only apparition, requires valid terrain and gaze angle; turn toward it and verify immediate disappearance. Manual events respect the occupied slot and reset the DREAD clock.
- Observe a daytime session, a torchlit night, multiple reloads, multiplayer with two viewers, and ordinary darkness exposure. Verify no overlap, no predictable cadence, no newly loaded chunks for optional traces, and no altered combat behavior.
     
The pure rule tests cover cadence, contextual selection and repetition. Full runtime validation in Fabric/Minecraft is still required.
