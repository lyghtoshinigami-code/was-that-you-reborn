# Pursuer V10 — Feral Traversal (experimental)

This branch preserves the installed model and existing clips. The nine authored
traversal animations are imported separately; the exporter never rewrites the
.bbmodel. The private alpha branch is intentionally not changed.

## Installation (PowerShell, from project root)

Requires the installed V10 geometry and Feral Mobility animation library.
Export the nine clips with Python if you have the Blockbench model:

```powershell
python scripts/export-pursuer-traversal.py "C:\path\The_Pursuer_V10_Feral_Traversal_Rigid(1).bbmodel" "C:\path\traversal.animation.json"
.\gradlew.bat wtyUpdatePursuerAnimations "-PwtyPursuerTraversalAnimation=C:\path\traversal.animation.json"
.\gradlew.bat build
$env:WTY_PURSUER_TRAVERSAL="1"
.\gradlew.bat runClient
```

Alternatively pass the exported standalone JSON directly. The importer validates
clip names, lengths, loops and installed geometry bone names. It preserves the
remaining clips and retains a .pre-traversal.bak backup. To disable physical
crawl, restart the client with Remove-Item Env:WTY_PURSUER_TRAVERSAL
(or omit that variable). Installed previews remain available.

## Preview

Use an open flat test area, with operator permissions:

* /wtydark stop
* /wtydark traversal_preview crawl_enter

Replace the last argument with crawl_loop, crawl_fast, crawl_exit, leap_up,
ledge_grab, pull_up, drop_down or deliberate_descent; tab completion is available.
A single stationary, non-combat preview plays the requested clip (loop or hold).
Remove the preview with /wtydark stop before requesting another one.

The leap, grab, pull-up and drop tracks contain root displacement. They are
preview-only until in-game physics/root-motion alignment is verified. They do
not replace ordinary walking or existing edge movement.

## Experimental physical crawl

Only for ordinary V10 encounters, on a level straight passage up to twelve
blocks long after ordinary navigation fails. The full 1.99-block width is
preserved; the synced low hitbox is 1.99 blocks tall. Entry and exit must fit
the full standing body. Terrain/loaded chunks, support, light, fluids and
solid entity shapes are rechecked. No block destruction, teleporting or
expansion into a blocked standing volume. A newly obstructed crawl may retreat
or enter the existing cornered exit. The body is not serialized mid-crawl.

## In-game acceptance checks (not yet run in this environment)

* Normal open-ground walk/run and legacy assets still work with the flag off.
* Preview each clip, including root clearance in an open area.
* Test a straight two-wide/two-high corridor, flat floor and five-block
  standing clearance at both ends. Check F3+B as well as rendering.
* Test an obstructed exit, newly placed light, liquids, narrow or unloaded
  terrain, and disabling the flag. Do not expect autonomous jumping yet.
* Use the existing motion diagnostics to inspect traversal stage and hitbox.

Visual fit is not proven by the collision size; fully test the authored rig.
