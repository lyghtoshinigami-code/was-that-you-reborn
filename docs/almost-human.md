# Almost Human — environmental evidence
     
Adds a terrain-aware trace subsystem to the DREAD scheduler. All new automatic scenes are created during gameplay, in already-loaded overworld chunks, not during world generation. There is no persistent autonomous character, background miner, pathfinder, external AI or extra timer.
     
## Trace catalog
     
| Command suffix | Evidence | Context |
| --- | --- | --- |
| `logger` | One cut natural trunk segment | Surface trees |
| `replanted_tree` | Partly cut tree plus its species of sapling | Surface trees |
| `fresh_stump` | Stump with unsupported leaves left to vanilla decay | Surface trees |
| `ore_work` (or legacy `miner`) | One exposed coal/copper ore removed from a partially intact vein | Natural cave wall |
| `crops` | Small 2×2 partially grown wheat patch with existing nearby water | Surface |
| `builder` | Workbench and cold furnace with modest materials | Surface/cave |
| `bridge` | 2–5 plank span across an existing small water gap | Surface |
| `stairs` | 2–4 aligned cobblestone stairs following a natural rise | Cave |
| `shelter` | Small 4×3 dirt/wood shelter, clear entrance and roof | Surface |
| `tunnel` | Short 2–3 block two-high recess in dry, enclosed natural stone, torch at its end | Cave |
| `pillar` | 3–5 dirt blocks beside a natural ledge | Surface |
| `warm_furnace` | Workbench and real furnace supplied with coal and raw copper; vanilla handles lighting/smelting | Surface |
| `dropped_items` | One vanilla item stack, 1–3 common items; ordinary despawn | Surface/cave |
| `unfinished` | Irregular incomplete L-shaped foundation | Surface |
| `explorer` | One or occasionally two ordinary torches on a valid floor | Surface/cave |
     
Examples: `/wtypresence trace bridge`, `/wtypresence trace tunnel`, `/wtypresence trace warm_furnace`. Use `/wtypresence manifestations` for counters. Existing DREAD status reports the next automatic opportunity. Operator commands bypass day unlock and scheduling, not spatial safety, and reset the DREAD cooldown on success. Try different terrain and face away from it if a command reports no safe site.
     
## Safety and cadence
     
- One optional trace per accepted DREAD opportunity; three context-selected attempts maximum. Each profile uses bounded local probes and at most 48 edits. Previous trace kind is excluded; last 24 sites exclude nearby repeats.
- All changes must be behind every nearby non-spectator player, at least 16 blocks from them, outside a 32-block bed buffer. Candidates are normally 26–54 blocks away and must already be loaded.
- The saved ledger records chunks touched by successful player block placement or breaking and excludes those chunks plus a four-block border. At 65,536 protected chunks it disables new Almost Human edits rather than discarding protection. Existing builds before this update are detected only conservatively by nearby construction markers, so use a copied world for the first playtest. Tool/bucket changes are not reliably captured by the placement/break hooks.
- Natural terrain modifications are limited to common exposed coal/copper, verified leafy trunks, soil and a tiny enclosed stone recess. Reject block entities at existing targets, liquids at edits, existing furniture, obvious construction, nearby entities, and open cavities bordering an excavation. No automatic valuable ore or house looting. The older opt-in door anomaly remains a separate DREAD trace and only closes unpowered wooden doors when not in view.
- Validate every planned edit before committing; revert applied states on write failure. No forced chunk tickets, worldgen hooks, actor work loops, or forced crop/leaf ticking. Some details are intentionally transient: leaves may decay, furnace fuel burns, and items despawn naturally.
     
## First playtest
     
Use a backed-up survival world (cheats enabled), test each command near its appropriate terrain, and check both terrain and multiplayer observer exclusion. Place/break a test block in a chunk, then confirm new traces never use that chunk. Reload and check stored sites/protection. Verify a warm furnace starts cooking on the next vanilla tick. Pure Java geometry/selection tests do not replace a full Fabric compile or in-game verification.
