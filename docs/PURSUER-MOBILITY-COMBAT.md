# Pursuer mobility and combat (V2–V6)

Based on Phase 5 (cdd2fd8). Consolidates the previously distributed patches directly into Java and integrates the 30-clip local animation library into the normal Gradle resource task. No installer is required. The Mind's persistence and cognition are unchanged.

Use the existing V9.7 geometry and textures. Put the authored 30-clip pursuer.animation JSON in Desktop/Nova pasta (2), or specify -PwtyPursuerAnimationDir. Build and run normally. The task validates clip names, durations, loop requirements and bone compatibility. Legacy V5.1 assets are still required by the build.

Includes local route-aware leaps up to seven-block gaps, movement bursts without a nearby player, running swipes, shield combo, animated hand contact for tower hook/grab, and Dead Silence motion clips. The leap route heuristic is local; the hand samples are calculated from the authored rig and require in-game alignment checks. No full compile or gameplay validation was performed in this integration environment. Test normal and acoustic encounters, flat bursts, three- and seven-block gaps, landing/repel, shield combo, tower grab, save/load and observer behavior before merging.
