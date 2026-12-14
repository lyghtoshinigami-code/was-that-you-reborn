# Directed cave expeditions
Iron progression overrides discretionary wood gathering/exploration when
basic timber is sufficient and food/essential crafting is not available or
needed. A detected cave is retained for 600 ticks and may override the
ordinary mining retry cooldown. Caves no longer require a shallow stone
ceiling plus stone wall and pre-existing illumination simultaneously.
Search examines reachable visible openings, floor/wall/roof geometry, and
downward routes with bounded candidate checks. Dark openings are considered
only with at least two torches; normal ore visibility remains unchanged.
Exploration follows successive visible frontiers within a cave instead of
declaring exhaustion at the first landing. Records traversed waypoints,
limits sessions to ten frontier arrivals and a bounded return trail, and
prefers caves with iron evidence. Fallback staircase may descend for iron
up to 24 steps, subject to lighting, tool and route restrictions. No
hidden ore locations, world seed lookup, teleport, or structure locator.
Status now reports cave target, discovered cave and frontier count.
Regression: start in jungle with stone pick and torches, verify discovery,
entry, continued underground movement, light placement, return, and
resumption. Full compile and gameplay pending.
