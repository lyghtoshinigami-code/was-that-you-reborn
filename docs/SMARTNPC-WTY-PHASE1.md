# REBORN — Smart NPC two-manifestation lab (Phase 1)

The original Smart NPC baseline was preferred in the user's practical test. This phase uses the same pinned 2.0.8 binary and runtime dependencies, with no copied upstream implementation and no custom movement or competing goal selector.

## Launch
    .\gradlew -p autonomy-lab -Pengine=smartnpc-wty runClient

The lab uses autonomy-lab/run-smartnpc-wty and first-run configuration files committed under autonomy-lab/smartnpc-wty-config. It leaves run-smartnpc, MineAgent and production REBORN unchanged. Existing new-lab configs are not overwritten. Use a fresh creative-enabled test world, then observe in survival.

    /smart_npc spawn_player WTYOther
    /smart_npc spawn_player WTYMimic
    /give @s smart_npc:player_npc_inspector

Move a few blocks between spawns. The upstream named spawn command sets the username before finalizeSpawn. The roster maps these usernames to distinct display names and interests. No random roster selection should be required. The two routine AI worker slots are a deliberate controlled-test choice, not a production population setting. Stay in simulation distance.
    /smart_npc resources
    /smart_npc trace all on
    /smart_npc trace all off

## Role contracts
Other: exploration, learning surroundings, mining, agriculture, cautious resource collection. Future: own home, observation and curiosity, PRIME-owned motivation.
Mimic: building, mining, agriculture, caution and chest protection. Future: player-pattern learning and player-inspired decisions, not an already-implemented imitation algorithm. No impersonation of real account names in this phase; WTYMimic is a fictional lab identity.
Both: no configured TROLL_HIT, TEAMUP, HUNT_PLAYERS or HUNT_VILLAGERS interest. Upstream emergency behaviors and random team assignment are still possible; don't claim that traits fully remove every social behavior.

## Acceptance
Observe each alone, then both together. Inspect actual interests, equipment, inventory, task transitions, home choice, pathing, resource workers, and server performance. Record initial equipment separately from earned resources: upstream completeSpawnInitialization invokes equipment commands and seedInventory, so this is not an independent no-grant survival test. Upstream starter inventory remains unchanged. Shared consciousness, dynamic role transitions, actual mimic learning, strict perception and independent progression remain unimplemented. Simultaneous bodies are permitted here only for comparison; production concurrency rules are undecided. GPL obligations and integration boundaries must be resolved before incorporating upstream code.

No compile or game execution performed here. Previous baseline launched successfully according to user's feedback, but the new roster and two-worker launch need verification.
