# Pursuer V10 — Complete Feral animation pack

Source: The_Pursuer_V10_Feral_Traversal_Rigid(1).bbmodel. The repository contains
the gzip-compressed animation export in 23 transport parts, checked by SHA-256.
It contains exactly 36 clips (159,648 numeric authored keyframes), not the rig or
textures. The existing locally installed V10 geometry and base asset pack are
still required. The Gradle task validates every clip's duration, looping and
bone names, merges the latest model's tracks, preserves unrelated legacy clips
and updates the existing attack_swipe alias. It saves a .pre-feral-full.bak
backup before replacing the library. No extra download/import is necessary.
The older standalone traversal property is no longer required.

```powershell
.\gradlew.bat build
.\gradlew.bat runClient
```

This branch enables experimental physical traversal and feral transitions
by default after the full asset marker has been installed. To compare against
the ordinary gait, restart with WTY_PURSUER_TRAVERSAL=0 and/or
WTY_PURSUER_FERAL_TRANSITIONS=0 in the environment.

## State mapping

* Standard walk, run, idle, authored idle variants and the existing standing
  swipe use the latest authored tracks. Idle selection only changes after a
  stable interval/complete loop; no random switch between walk and run.
* Real running onset, stopping, turning and landing/stumbling use the
  corresponding transition; running may immediately reclaim the controller.
* Crawl enter/loop/fast/exit own the existing bounded low-corridor fallback,
  including standing-space checks, 1.94×1.90-block reduced hitbox and native collision.
* A real vertical traversal fallback has no fixed height cap. Two-block edges use Leap Up directly; higher clear climbs use Leap Up, Ledge Grab and Pull Up. Both Drop Down and Deliberate Descent can traverse any supported landing within the dimension build range. Drop Down requires actual recent running motion (five-tick edge-braking grace); walking uses Deliberate Descent. Durations scale with height and synced clip rates follow the physical phases. Normal one-block stepping, horizontal territory, light, loaded chunks, fluids, event-specific territory and native collision remain checked. Gravity returns on interruption/landing; no teleport or block modification.
* testing_light uses the existing first witnessed adaptation crossing when the
  body can safely stop. Light/repulsion retains higher priority.
* shadow_vanish plays after the existing terminal cornered roar, adding its
  64-tick presentation before discard. DEAD SILENCE intro and repel continue
  using their dedicated existing clips.
* The transformation-to-humanoid sequence remains unchanged. Stand-up/idle/down
  and other existing event-only legacy clips are preserved.
* Ledge Grab and Pull Up are connected to real supported climb phases. Manifestation, wall/window/low-window/upside-down peek and peek_withdrawal remain scene-specific previews; don't substitute them for ordinary walk/run.

## Preview every authored clip

In an open test world with operator permissions:

```
/wtydark stop
/wtydark animation_preview crawl_enter
```

Tab completion lists all 36 names. /wtydark traversal_preview also works. Only
one stationary preview is active. Remove it with /wtydark stop.

## Acceptance checks pending in Minecraft

Run the full build and exercise open-terrain run/stop, a 2×2 low straight
corridor, obstructed exits, short drops and real upward jumps, light first-crossing,
the terminal exit, and each preview. Verify in F3+B that the low collision
body and rendered model match. Verify the updated V10 geometry is compatible.

The old arm-contact IK calibration is disabled for the new package by default;
use WTY_PURSUER_CONTACT_IK=1 only for recalibration tests. The authored bone
tracks remain intact.

## Vertical traversal test

With the full V10 pack installed, in an open test world place the creature at the base of a two-wide ledge or above a clear descent with room for its complete standing body at both ends. The admin `/wtydark ai vertical` requests the actual checked vertical move toward the command player's current position. It rejects flat ground, missing landing support, obstruction, liquids, light constraints and out-of-range height. Use `/wtydark ai status` to view vertical phase and clip. The automatic fallback uses its normal navigational evidence instead. Test a 2-block rise, a tall climb, a deep walking descent and a running drop, a blocked landing and a newly obstructed segment. Normal full-V10 vertical territory now follows the dimension height rather than the former fixed roaming Y radius; the horizontal radius and special event region remain intact. Server movement and visual playback still need in-game testing.

## Animation activation and troubleshooting

The complete pack is imported by default during resource processing, even when the old local V10 animation stamp is missing. The existing compatible geometry, texture pack and base installation are still required. Runtime activation verifies the actual clip library instead of requiring the full-pack or traversal stamps. The server synchronizes locomotion transition and idle clip IDs. A partial navigation path no longer suppresses all traversal probes. Night orbit waypoints can use the same validated geometry actions without acquiring a target; acoustic encounter rules are unchanged. `/wtydark ai animations` reports the loaded count; expect `V10=true full=true clips=36/36 traversal=true`. `/wtydark ai status` reports the active feral and physical clips and the latest traversal probe. `/wtydark ai crawl` requests a real checked crawl towards the operator location. The Minecraft build/runtime verification remains pending.

## Two-block crawl clearance

The physical crawl footprint is 1.94 blocks wide and 1.90 high, with full standing space independently checked before recovery. The asset import applies a proportional 0.67 root scale only to the four crawl clips, easing in and out during enter/exit while scaling the root offset to preserve ground contact. This compensates for the supplied rigid animation's over-wide horns and arm sweep without distorting proportions or altering any standing animation. This is a conservative visual fit based on sampled source-model bounds, not a new hand-authored crouching pose. Validate the collision and visual alignment in Minecraft with F3+B and a straight tunnel of exactly two blocks wide and two high, open standing areas on both ends, and enough light conditions for the ordinary creature. A full runtime check is still required.

## Mixed-posture navigation

Ordinary destination routing now compares the standing path with a bounded collision-checked level graph whose edges support standing and crawl. Crawling is not gated on path failure: reachable winding tunnels, intermediate turns, and targets inside the low corridor are eligible. The first low segment is committed with precise standing approach waypoints and reduced-body waypoints; the creature stands up only where its full height and footprint fit. A target inside a low corridor is a valid endpoint; the body remains low and can evaluate a new observed destination or retrace its validated trail. Straight ordinary routes remain preferred when cheaper. The bounded graph covers up to 26 horizontal cells in each direction and 520 explored posture states; stairs and vertical changes still use the existing ordinary/vertical navigators. The same geometry route can be used for an actual acoustic sample or orbit waypoint; existing event bounds, light rules and sensory mode remain authoritative. No changes to attack behavior. Runtime testing remains pending.

## Vertical route selection

The ordinary destination router now evaluates a checked climb/drop alongside the standing path even when native navigation can reach its destination. The comparison uses physical travel length and remaining distance, so an ordinary short staircase can win. The planner tests nearby supported centre-lines and approaches up to four blocks from its aligned start. One-block steps remain ordinary; multi-block upward moves use Leap Up or the Leap/Grab/Pull sequence and downward moves select Deliberate Descent or Drop Down from actual recent running motion. Existing light, collision, support, loaded-world and event-region checks are retained. These are local vertical candidates toward objectives with a height difference, not a global three-dimensional graph for arbitrary intermediate cliffs. Runtime Minecraft verification remains pending.
