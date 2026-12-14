# Iron progression recovery v3
User session 19:50–20:39: 64 failed mining goals, including 23 remembered_mine_unreachable, 66 failed builds, 44 completed surveys, 12 failed furnace placements, no logged iron pickups. Legacy DPS labels indicate pre-gate-2 code. This patch builds on gate 2, not on the older runtime.
- Retire unproductive failed mine sites from the iron candidate set, bound retries for productive sites, and prefer a fresh feasible staircase/cave over an unproductive remembered route.
- Invalidate broken resumed routes even after partial traversal, and avoid double recording the same failure.
- Keep early iron progression ahead of shelter even during cooldown; still allow food and safety needs.
- Prefer visible exposed ore without forcing charcoal production, and replenish expedition light before the final reserve.
- Attempt a visible reachable surface exit if the saved return trail fails; no teleport or fabricated resources.
- Identify runtime build policy in PLAYER PLAN lines and log explicit dependency chain, iron and torches.
Limitations: no full Gradle build or in-world test in this environment. Existing saves are not reset. A zero-yield failed site remains excluded until it is rediscovered through actual exploration and evidence changes. New unit test is included but not executed in Minecraft.
