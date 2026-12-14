# Wood provenance and house planning
Player BlockItem placements of logs, planks and leaves are tracked by dimension
and position after successful placement. The humanoid records its own practice,
recovery and house placements separately. Entries persist in the shared memory
(up to 32768 positions), and player and humanoid block removal clears entries.
Autonomous harvesting and terrain recovery avoid known placed wood and planks.
Unknown logs use conservative vertical trunk and natural non-persistent leaf
evidence; this is a heuristic, not a world-generation provenance database.
Blocks placed before installing this update, command/piston changes and modded
placement paths may lack provenance. Natural branches may be missed.
House selection requires a clear footprint and canopy clearance, no wooden floor,
and no tree-density bonus. Only actual recorded house blocks matching the
selected palette and structural role count as construction progress.
Invalid incomplete legacy sites are abandoned without destroying blocks.
Completed legacy houses are preserved. Solo BUILD cannot fall back to random
practice placements when there is no valid house project.
Regression: place logs beside a real tree, allow collection, restart and verify
placed blocks stay protected; start a new house near trees; verify only its
own correct placements increment progress. Full compilation and game test pending.
