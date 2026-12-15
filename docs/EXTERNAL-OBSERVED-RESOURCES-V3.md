# External observed-resource experiment v3
Base: cc0ab42; movement-owner v2 confirmed by user's first iron pick in approximately three minutes. This change retains the external task engine, inventory, movement and physical actions.

## Discovery
- Both close and asynchronous full-chunk BlockScanner discovery are replaced for OtherPresenceEntity only. Observations come from first-hit visual rays from its eyes, with existing WTY illumination checks and unloaded-chunk boundary clipping. 256 block maximum distance; eight rays every two ticks. Exact block states are retained in a bounded, dimension-separated recent memory (48 per type, 2048 total, 1200 ticks). Near block placement events must pass a fresh line-of-sight test. Worker-facing queries use immutable snapshots.
- Automatone legitMine enabled, diagonal inference and internal hidden-neighbor mining goals disabled, asynchronous ore rescans disabled. WorldScanner and MineProcess searchWorld/addNearby are restricted to the same visual knowledge; no cached ore coordinate shortcut. Mining-drop candidate rejected if not perceived.
- When an ore collection task has no candidate, choose a generic depth and bounded prospecting waypoint independent of ore distribution, or survey the surface if without light. Use the original GetToBlockTask/PlaceBlockTask for actual traversal and torch placement. Request 16 real torches before the first iron/diamond pick milestone when supply is low. Resource/recipe tasks remain upstream.
- Other PlayerEngine bodies are unaffected.

## Limits / validation
This restricts the inspected block discovery pathways, not a complete sandbox of all upstream world reads. Pathfinding still reads terrain for collision/cost/navigation and may plan through unobserved geometry; other upstream entity trackers and container knowledge are not fully audited. Vision is sampled, not a literal rendered viewport. Visual memory is per manifestation, temporary; persistent WTY memory is unchanged. Upstream recipe/fuel choice remains unchanged (torch recipe requests coal), and lighting/ore acquisition behavior must be tested; no claim of a successful build, mixin application, or live progression for this revision. Required mixins intentionally fail loudly if upstream API changes.

Sources: https://github.com/Goodbird-git/PlayerEngine/tree/1.21.1-arch
