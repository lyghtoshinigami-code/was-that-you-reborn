# Strategic knowledge and spatial memory V1

The training humanoid now derives an objective from actual inventory and equipped
items: stone pickaxe, iron tools, iron armor, then maintenance. The objective
and latest subtask/quantity are saved; the next dependency is recomputed after
interruptions so collected resources are not counted twice. Existing survival,
food, light and safety routines retain priority. This is a bounded dependency
planner, not a general recursive task stack.

The iron objective counts raw iron and ingots and targets the actual remaining
iron deficit. When searching specifically for iron, other ores do not count
towards its quota. In the Overworld the generic altitude preference favors
Y=16 and Y=232; no world seed, ore locator or hidden ore lookup is introduced.
After unsuccessful ore search, exploration temporarily takes precedence.

The spatial memory stores at most 64 mine/cave sites and 96 visited regions.
Each mine records dimension, entrance, traversed steps (up to 48), heading,
depth, observed stone/iron yields, last use and failure cooldown. The current
exit trail is independent of the saved site. A new mining action first checks
known reachable sites and physically retraces the route. New staircase entrances
are disallowed within eight blocks of remembered entrances; abandoned sites
are retried after bounded cooldowns rather than immediately erased. Floors
supporting remembered mine routes are protected. Visited regions influence
exploration for one in-game day.

Regression scenarios:
- Interrupt an unfinished staircase to collect wood, then mine again. Verify
  MINE reuse in logs and return to the original site.
- Restart the world; inspect strategy status and verify known sites remain.
- Block a remembered route. Verify route cooldown and alternative exploration.
- Give iron ingots/raw iron and partial iron armor. Verify remaining objective
  is recalculated from the real inventory, not an invented resource count.
- Confirm no hidden ore targets or teleportation.

Known limits: no full wiki/recipe dependency graph, no general task stack,
no complete spatial map; sites outside the loaded and reachable radius remain
stored but are not force-loaded. Existing cave and staircase physical limits
still apply. Integrated game tests and compileJava are required.
