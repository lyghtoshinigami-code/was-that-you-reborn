# THE OTHER PRESENCE — native Survival milestone (work in progress)

Branch: `autonomy-cleanroom`. No Smart NPC, MineAgent, AI Pal, Baritone or external AI service is in the Other's path.

## Audit (what already existed)
* `OtherPresenceEntity` is a native `PathfinderMob` with its own brain: `PresencePlayerBrain`, `PresenceIronPlan`, `PresenceStrategy`, `PresenceSurvival`, `PresenceTemperament`, `PresenceSpatialMemory`, `PresenceMemory` (inventory, home, stations, evidence). `ManifestationController` already keeps the profile Other in its own slot (`playtestOther`), so a Pursuer in `body` and the Other coexist.
* `OtherPresenceEvents.tickAuto` already respawns the body from `PresenceMemory` for the saved `autoOwner`, spawns it hidden (`nearbyCover`, 25-40 blocks) and keeps it near its owner.
* Only the `otherSurvivalPlaytest` profile ran something else: it called `/wtylab spawn other`, a command of the Smart NPC lab, and added Smart NPC, its mixins, config and Architectury 13.0.11 to the build.
* Still coupled to PlayerEngine, **not removed in this change**: `OtherPresenceEntity` implements `IAutomatone`/`IInventoryProvider`/…, `PresenceExternalSurvival`, five `Wty*` mixins, `fabric.mod.json` `depends.playerengine`, the `curse.maven` dependency in `build.gradle`. The native brain runs when the external lease is not active (`externalEnabled()` false); the lease is optional per task.

## Changed
* `build.gradle`: the profile no longer adds Smart NPC sources, mixins, `depends.smart_npc`, dependencies or config. Architectury is 13.0.8 again. The profile still selects `run-other-survival/` and `-Dwty.otherSurvivalPlaytest=true`.
* `OtherPresenceEvents`: the profile no longer dispatches `wtylab spawn other`. From day 2 (`OtherSceneDirector.bodyMayMaterialize`) the first eligible Survival player becomes the owner of the single persistent Other, and the existing `tickAuto` spawns/respawns it. No command, cheat or second client. The first day is plain Survival.
* New pure-Java logic with tests (no Minecraft imports):
  * `OtherHabitLedger`: witnessed / curious / tried / confirmed / adopted per (player, habit, context); chance of repeating grows with repetitions and results; per-player attribution; text persistence tolerant of damaged lines.
  * `OtherSenses`: what the Other may know: sight needs line of sight and range, sound has its own range, a sound never tells the item.
  * `OtherConcealment`: hidden-spawn test against every viewer (third-person/turn margin, wide cone), wait in open ground, walk before relocating, relocation only after real separation, never while observed, with cooldown; gaze reaction is never the first frame.
  * `OtherSceneDirector`: day windows 1, 2, 3, 5, 7, 10, 12+; context preconditions; interval, per-scene cooldown, no back-to-back repeat; defers when a Pursuer scene is active (the Other keeps existing); one-time home-discovery award for the achievement; day-12 extension point.
  * `OtherTaskResume`: interruption stack that resumes at the same step; stuck analysis that does not count observing/resting/short waiting; cause, a different approach per attempt, temporary abandonment with a logged reason.
* `PresenceMemory`: persists the habit ledger and scene state; while the Other (not the Pursuer) has line of sight, an off-hand item the player holds is witnessed with its light context (`dark`/`covered`/`open`), once per change.
* `/wtypresence status` also prints the learned habits and the scene state. `/olha` and the other commands are untouched.

## Verified here
* 43 JUnit-style checks in `Other*Test` run and pass (run with a minimal local runner because JUnit 5 could not be downloaded in this session).
* The edited Minecraft-dependent files (`OtherPresenceEvents`, `PresenceMemory`, `OtherPresenceEntity`) parse; `build.gradle` braces balance.

## NOT verified (needs your machine)
* **Nothing was compiled against Minecraft/Fabric.** This session cannot reach the Fabric, Architectury or Maven Central repositories, so `./gradlew build` was never run. Expect to fix small compile errors in the edited Minecraft-dependent code.
* No game was launched. Nothing below was observed in-game: first appearance hidden, single Other after save/quit, Pursuer at night in the same world, habit witnessed.

## Not implemented yet
* Scenes are not staged: `OtherSceneDirector` decides, but no entity behaviour consumes `Run(scene)` (tree peek, fence watch, imitation, house entry, achievement trigger). The existing watcher/curiosity behaviours are the base to attach them to.
* The Other does not yet *apply* a learned habit (for example moving a torch to its off hand before a cave). Only capture and persistence exist.
* PlayerEngine is still a hard dependency and the external lease can still own a task.
* Gaps from the brief not audited or changed: 16-chunk perception budget, mining access/exit, water exit, shelter/farm needs, armor visibility, multiplayer reposition across several viewers, performance with the Other active.

## First in-game check
Run `./gradlew runClient -PotherSurvivalPlaytest=true`, create a Survival world with cheats off, play until day 2, then `/wtypresence status` (needs permission 2; use "Open to LAN" with cheats if the integrated server blocks it). Look for `training=true`, one body, and `learned=[...]` after holding a torch in the off hand in front of it.
