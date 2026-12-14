# Player autonomy definitive — stabilization gate 1
Base: f8956901db777aa00e55feba2f9164f85075a864. Backup branch:
backup/player-autonomy-f895690. Working branch: player-autonomy-definitive.

## Audited defects and changes
- Sprint jumping was gated by modulo-20 timing, a one-in-five random choice
  and a >100 tick cooldown; gaze scanning could also repeatedly cancel forward
  sprint. Replaced the random gate with a bounded 24-tick grounded travel policy
  and inhibited idle gaze scans during running, while retaining work/ledge,
  hunger, clearance and directional checks. Real speed and animation unverified.
- Station recovery did not exist; distance or blocked route could cause a new
  craft. Added portable recovery at WORK goal boundaries with real reach,
  tool checks, timed block break and the existing physical drop collector.
  Actual inventory increase is required to report recovery. Stations placed
  at a house site are permanent; busy furnaces are not dismantled.
- Persisted placement provenance for newly placed tables/furnaces. Player
  break/placement invalidates the record. Unknown legacy ownership is not
  enough to dismantle a station. Solo furnace adoption disabled; this can
  require replacing an old unverified furnace once. Route or capacity failure
  may defer recovery. No claim of full transaction persistence across reload.
- Table/furnace recipes now check existing carried items, known station and
  pending recovery. Local recipe cooldown no longer automatically generates
  a roaming objective. Material/ore search still uses existing routes.
- Home visit no longer cancels productive goals and forces an all-night wait.
  Periodic returns only start at a goal boundary. Support project cooldown
  lengthened so equipment work is not continuously displaced.
- Water movement discards a stale land jump when no navigation route exists.

## Evidence
The isolated PresenceStability policy was compiled with OpenJDK 21 and exercised
by a standalone exhaustive PolicyProbe: 114 checks passed. This is not a
Minecraft test and not execution of the Gradle JUnit suite. Four JUnit methods
cover the same policy categories in the repository. Full compilation and
runtime tests are NOT validated: the available container cannot resolve
github.com and has no Gradle dependency cache, Minecraft assets, or running
Ollama. Previous full-build asset blockers also remain to be checked locally.
No workflows were run. No world/seed was tested. No claims of parity.

## Required gate before promotion
Run gradlew compileJava, test, build (without excluding required asset tasks).
In a disposable world, observe actual station item count and coordinates,
sprint jump, river crossing, cave exit, first iron, complete house, crop
growth/harvest, diamond acquisition and restart. Repeat with at least three
seeds and Ollama on/off. Record failed scenarios before fixing them. Qwen
strategic extension, broader autonomy, durable projects and in-world GameTest
coverage remain outstanding. Do not merge this candidate as a definitive
overhaul until the gates pass.
