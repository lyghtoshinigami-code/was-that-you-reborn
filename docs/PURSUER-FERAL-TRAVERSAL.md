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
  including standing-space checks, 1.99-block hitbox and native collision.
* Leap and descent presentation follows actual airborne movement; it does not
  teleport, change gravity or add root displacement to the physics. Short-drop
  presentation chooses drop_down or deliberate_descent by real planned height.
* testing_light uses the existing first witnessed adaptation crossing when the
  body can safely stop. Light/repulsion retains higher priority.
* shadow_vanish plays after the existing terminal cornered roar, adding its
  64-tick presentation before discard. DEAD SILENCE intro and repel continue
  using their dedicated existing clips.
* The transformation-to-humanoid sequence remains unchanged. Stand-up/idle/down
  and other existing event-only legacy clips are preserved.
* ledge_grab, pull_up, manifestation, wall/window/low-window/upside-down peek
  and peek_withdrawal are installed and individually previewable. Their
  dedicated world staging or climbing action is not connected automatically
  by this changeset; don't substitute them for ordinary walk/run.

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
