# PREDATORY INTELLIGENCE — DEFINITIVE OVERHAUL / pass 01

[Relatório da revisão seguinte e testes em Minecraft](PURSUER-VALIDACAO.md)

Baseline: 41d54fc792d0e52b5a74662397927a1d89362857. Backup: backup-pursuer-before-definitive-overhaul.

## Verified code findings
- Active path validation previously stopped the navigation before the progress observer could register the reason. Separate terrain and constraint failures; record ordinary physical failures before clearing the old waypoint.
- Direct pursuit tried to replace an already usable path each tick. Retain the committed route when target displacement is small and progress continues.
- Native paths were excluded from full-body centerline correction. Apply it to ordinary V10 paths regardless of planner, preserving native collision and movement caps.
- Position rounding could mark a passage as successful before reaching the cell center. Learn from centered grounded samples and break observations in scripted poses.
- Avoid redundant raised endpoints and three light-segment checks for flat local edges.

## Validation
Added pure policy tests; run the full build on the actual project checkout. Existing Phase 2 CI does not target this branch. In-game trace: set WTY_PURSUER_TRACE=1; collect WTY PURSUER ROUTE, LOCAL and TRACE lines. Compare terrain/constraint rejection counts, stall counts, and physical movement in the same jungle, cave and flat world. Do not claim live improvement from static review alone.

Remaining audit: native integration and step transitions, acoustic state lifecycle, animation clocks, runtime profiling and reproducible before/after live scenarios.
