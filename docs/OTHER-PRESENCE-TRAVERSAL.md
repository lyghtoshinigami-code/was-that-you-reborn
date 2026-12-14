# Local traversal alternatives
Training humanoid walks at ledges instead of automatically crouching. When
a conventional route fails, it may select a short gap, a bounded survivable
drop, a visible water landing, or an adjacent higher ledge reachable by
pillaring. Actual movement inputs, jump control, gravity, collision and
damage remain authoritative; there is no teleport or fall immunity.
The fall budget estimates vanilla damage, reserves health, rejects hazards
and unknown landing columns. Pillars require carried solid building blocks
and clear vertical space, and consume one block for each successful jump
placement. Maximum planned pillar height is eight blocks. Cave approaches,
mine returns and fallback exploration use the same local planner.
Directional placement sets furnace/chest facing opposite to body facing and
log axes to the clicked face where supported. This is not the full vanilla
BlockPlaceContext system for arbitrary blocks. Tests and game validation
required; no general parkour pathfinder or long-distance jumps.
