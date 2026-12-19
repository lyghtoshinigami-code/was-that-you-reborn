# Other Presence — psychological prototype

Run with `./gradlew runClient -PotherSurvivalPlaytest=true` (Windows: gradlew.bat). New isolated run directory: run-other-psychological.

The playtest no longer installs Smart NPC or calls its spawn command. Native timed encounters resume from day 2, with curiosity unlocked on day 3. Before day 7 curiosity primarily watches and retreats; from day 7 it may use the existing learned wood imitation/exploration routines. Persistent PresenceMemory remains the source of witnessed actions and carried items. The full autonomous training planner is not invoked by this playtest. Pursuer retains its normal encounter director; these timed manifestations share the existing normal slot.

PlayerEngine remains a build/runtime dependency because OtherPresenceEntity implements its interfaces; this is not yet a dependency-free jar. No new house, door manipulation, shared Pursuer decision integration, or crafting behavior is implemented in this milestone. Bodies are temporary, not a continuously simulated player. No build or in-game validation was performed in this environment.

Validation: compileJava, then create a fresh survival world. Confirm day 2 peripheral events, day 3 curiosity, retreat on discovery, day 7 witnessed wood imitation, memory across restart, and normal Pursuer encounters. Check no Smart NPC dependency or spawn command is present in the test profile.
