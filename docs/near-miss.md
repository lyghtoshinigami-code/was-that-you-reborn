# NEAR MISS — Almost encounters
     
A new optional event family inside DREAD. The Pursuer is exclusively the large physical creature; none of these scenes schedules a chase. The Other Presence's three short silhouette variants use the existing encounter-exclusive humanoid body; name and boat images are client-only. Nothing new runs continuously in the world.
     
| Kind | Scene |
| --- | --- |
| doorway | A peripheral silhouette near a real wooden doorway moves toward a short occluded route. |
| tree_peek | A silhouette at the edge of tree cover retreats out of sight. |
| tunnel_crossing | A peripheral figure crosses toward an occluded cave/tunnel route. |
| name_tag | Brief fictional `unknown_` nametag near an occluded loaded point, never an actual player's name or skin. |
| retreating_steps | Two to five spatial steps recede along real walkable ground. |
| closing_door | An open wooden door appears to close with its sound; if only a closed door is available, a single closing sound. No actual door is moved. |
| stair_steps | Two to four footsteps ascend real stairs or ladder blocks and stop on approach. |
| drifting_boat | A short-lived empty client-only boat image drifts across a verified loaded water path. |
| mining_stops | Several mining sounds stop at approach/visibility; where Almost Human can safely plan it, a nearby real tunnel remains. |
| building_stops | Interrupted placement sounds with an optional protected natural-terrain unfinished build. |
| fresh_item | A newly dropped low-value ordinary item at a protected, unoccupied natural spot. |
| fresh_tree | A freshly cut natural trunk, low-value log drop and ordinary leaf sound; vanilla leaves may decay. |
| voice_reply | Original fictional interrupted speech shortly after an authorized mic utterance; no sentence copying or new capture. |
| knock_reply | A wood-door strike may be followed by a single knock from its far side. |
| mining_reply | A recent actual block break may be followed by a single nearby stone-breaking sound. |
| warm_camp | A real natural-terrain workbench, operating furnace and fresh item; a remembered camp can expand two times after visits. |
     
## Cadence & preservation
     
Day 2+; more specialized scenes unlock days 3–4. DREAD alone owns the opportunity: initial 6–15 active-play minutes, separate 12–45-minute cooldown after an attempt, and 4–12 minutes of optional peace after success. Existing False Comfort quiet periods and physical priority remain. Two most recent variants are saved; existing voice cooldown is shared by voice replies. A failed scene does not force a manifestation; up to four candidate kinds are tried without emitting more than one scene. Short sound sequences stop on approach, direct view, leaving range or a physical encounter. Glimpses use the existing direct-glance removal and local render latch; no pursuit or damage.
     
Real structural changes use Almost Human's existing protected-chunk, bed, natural-envelope, no-chunk-loading and out-of-view checks. Camps store at most eight sites and four contributed blocks per site, not a persistent actor. A camp must have been visited within 12 blocks, then left for at least 20 minutes of active game time, and remain unmodified and hidden. A later opportunity can place two modest additional wooden blocks; it never refills a furnace or takes items. Sites in protected/player-modified terrain are skipped. If the memory is full, a new camp is skipped rather than replacing a known site. Leaves decay naturally; drops obey ordinary vanilla despawn. No guaranteed proof.
     
The boat and alias are temporary client-side images using a reserved negative entity ID, with no server entity, inventory or vehicle. They respect the client visual-off setting and expire/cancel on close approach, death, sleep, dimension change, physical encounter or disconnect. Door images use the False Comfort client block update and restoration. Rendering and interaction behavior require actual client validation.
     
## Test commands
     
In a backed-up overworld, operator in Survival: `/wtypresence dread nearmiss <kind>` (the 16 names above), and `/wtypresence dread nearmiss cancel`. A command bypasses automatic day/time and reaction timing, but not scene constraints, physical slot or permission gates. `/wtydark status` shows count, last variant, next cooldown and tracked camps.
     
Voice: additionally opt in with `/wty consent allow`, `/wty dread original on`, `/wty dread reply on`. Requires the existing private owner-only Simple Voice Chat and local eSpeak setup. `/wty dread reply off` disables response, with no new audio/transcript storage; ordinary speech consent and original permission are prerequisites. The only new input is a short-lived end-of-speech timing from the existing authorized mic session. The reply is chosen from curated fictional Interrupted Speech candidates and is not inferred from the content of speech.
     
Test each terrain-specific variant, save/reload the camp ledger, approach while sounds are playing, revoke microphone permission, turn toward an apparition, spawn a real Pursuer, disconnect and verify no client image remains. Full Fabric build and actual in-game/multiplayer playtests are required before release.
