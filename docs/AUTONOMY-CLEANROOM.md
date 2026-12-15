# REBORN — autonomy cleanroom

## Decision
Freeze the V12 integration at 8118be7. No more changes to native AI or its external adapter until an alternative demonstrates actual survival. This branch adds a standalone Gradle project, not another humanoid patch. The existing REBORN project, assets, source and run/saves are unchanged. Launch with -p autonomy-lab so the root WTY build, PlayerEngine, all old AI controllers, voice and Pursuer assets are not loaded. Each candidate has its own run directory.

## Evidence and candidates (2026-12-15)
* AI Pal 1.0.0 (Fabric 1.21.1, Modrinth XbUKPUV0): server-side synthetic players, autonomous work without an LLM, native survival interactions and documented navigation including vines and swimming. Publisher reports 543 unit tests, 71 GameTests and client lifecycle checks. This is a black-box comparison only: ARR license forbids assuming source reuse or redistribution rights. Author claims are not independently reproduced.
  https://modrinth.com/mod/ai-pal/version/XbUKPUV0
  https://modrinth.com/mod/ai-pal
* MineAgent 1.0.1 (Fabric 1.21.1): LGPL-3.0-only upstream project, fake-player architecture and local Ollama provider. Candidate for a maintainable source-based replacement if its live results pass and license obligations are respected. Release gates cover native lifecycle, world-backed integration and component tests, not proven autonomous progression. No paid service required for local provider; local model adequacy unproven.
  https://github.com/bingdongni/MineAgent/releases/tag/v1.0.1
  https://github.com/bingdongni/MineAgent/blob/main/README.en.md
* PlayerEngine 1.4.0: official newer release with recipe, smelting and farming improvements. Not selected for immediate integration because the current 1.1.11 adaptation and repeated physical authority transfers have been a source of defects. Could be separately benchmarked later; update alone is not proof.
  https://modrinth.com/mod/playerengine/version/msqQbeg3
* Mineflayer: mature player-protocol API, but introduces a separate connected client, authentication/protocol/mod compatibility and a separate process; autonomous policy still needed. Not first choice for transparent singleplayer Fabric distribution.
  https://prismarinejs.github.io/mineflayer/

## Run first benchmark (PowerShell, repository root)
    .\gradlew -p autonomy-lab -Pengine=aipal runClient

Create a NEW test Survival world with commands enabled, summon:
    /pal summon autonomous Presence
    /pal status

Do not configure any LLM for this first benchmark. Do not issue resource commands, give items, teleport the agent or change its game mode. Use spectator mode for the observer only. Keep chunks loaded; record actual starting inventory, elapsed time and results. This is a separate game installation for evaluation, not The Other Presence implementation.

## MineAgent (default candidate)
The launcher now downloads the exact Fabric runtime JAR and official release checksum manifest automatically, verifies SHA-256 before Loom resolves the dependency, and caches the verified files in the ignored local-mods directory. No manual download or file copying. The manifest is retrieved from the same official release, not independently pinned. Failed or mismatched downloads abort launch.
    .\gradlew -p autonomy-lab -Pengine=mineagent runClient

Configure the existing local Ollama through MineAgent's UI, following its official guide. Select Survival and ask it to progress autonomously without external help. Do not use a paid API key. Do not publish private config or unsanitized logs.

## Acceptance, not subjective impressions
Compare identical seed/settings in separate fresh worlds, at least three different seeds. Suggested initial window: 30 minutes per seed, extending if measurable progress is ongoing. Record initial and final real inventory, health, task logs, actual mined drops, craft and furnace receipts. Required minimum: obtain wood and stone tools, obtain iron tool and recover from ordinary vegetation, terrain and water obstacles without manual intervention. Restart and verify state persistence. Then test food, shelter, storage and later progression. Observe for repeated wood/idle loops, invalid inventory gains, unloaded-chunk access, teleportation or hidden ore scans. Reject any privileged behavior that cannot be disabled. Require repeated game-world success, not just unit tests. Only then select an engine.

## Architecture after acceptance
One player-compatible body and one physical executor. WTY owns horror presentation, manifestation schedule, memory, identity and high-level intent, not per-tick survival movement. Integrate only through supported interfaces or licensed source, no private source copying. Preserve Pursuer and the other horror events. Existing WTY autonomy remains archived and not part of this lab. No promise of invisible player list, modpack compatibility or drop-in WTY integration: those require explicit validation.

## Current status
The project files and dependency coordinates have been prepared from the existing repository's Minecraft/Fabric/Loom configuration and the published candidate metadata. No Minecraft launch, build or game benchmark was performed in this environment. No engine has passed the acceptance gate yet. This is a clean, reproducible evaluation path, not a claim of a definitive finished implementation.
