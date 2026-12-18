# V10 large-body navigation

The native ground A* now uses the actual nearly 2 x 5 block collision volume (1.99 x 4.99 to avoid integer expansion in the evaluator). The visual rig is unchanged. Path destinations are aligned to the native footprint anchor. The same volume checks loaded chunks, terrain collision shapes and lava; flat route legs are swept before acceptance. Stair/slab height comes from native floor resolution. The specialized navigation disables early corner skipping and requires the body center to arrive before the next turn. Walking, running, listening, ordinary drops and attack logic are retained.

Validation checklist (in game):
- Open ground and 90-degree turns.
- Straight 2-wide / 5-high corridor, and a 1-wide / 4-high blocked corridor.
- Stairs and slabs; 1–3 block descending steps; dead-end recovery.
- Closed doors, fences, low ceilings, mobs and corners.
- Darkness and DEAD SILENCE light/territory rules.
- Inspect WTY_PURSUER_TRACE for remaining route stalls and actual body size.

The new pure dimension and waypoint policy has unit tests. Full Fabric build and world tests must be performed on a checkout with dependencies.
