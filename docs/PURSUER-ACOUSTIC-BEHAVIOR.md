# Acoustic behavior — patrol, target, pursue
- Blind entity selects short collision-aware wander paths, pauses randomly, and never chooses a player as a navigation goal.
- A nearby audible player game event immediately locks navigation and body yaw. The authored target_acquired clip (0.65 s) is played and held. The model's non-head bones are frozen at their first target keyframe; only the head receives the remembered acoustic yaw. Reaction lasts 20–40 server ticks. New samples update the acoustic origin without restarting reaction.
- Pursuit uses the run clip and navigates toward the last sound location at speed multiplier 1.45; upon arrival, investigate. 100 ticks after the last stimulus, forget and resume patrol.
- Manual spawns react to game sounds too. Simple Voice Chat remains strictly scoped to the existing DEAD SILENCE session permission, with no audio decoding, recording or player tracking between signals.
- The existing contact attack, repulsion, sounds, achievements, assets and THE VOICE files are unchanged. Full in-game visual and navigation validation pending.
