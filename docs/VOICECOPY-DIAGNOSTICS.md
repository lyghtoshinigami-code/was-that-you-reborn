# VoiceCopy — Manual acoustic diagnostics

This change isolates the existing authorized private diagnostics from conversation and spatial event selection.

- /wty test: attempts an existing labeled montage; if no valid montage is available, explicitly announces the separate whole-recording self-echo fallback (if already authorized). An echo is not a successful VoiceCopy test.
- /wty test copy: strict montage-only diagnostic. No fallback. Reports SEM_FRAGMENTOS, COBERTURA_INSUFICIENTE or SEM_COMBINACAO_VALIDA when there is no candidate.
- /wty test signal: two synthetic electronic tones via the same private audio transport; no recording, text generation, or voice imitation. Requires existing private fragment/learning authorization. Useful before talking into the microphone.
- /wty test echo: separately identified playback of the owner's own recognized whole recording.
- /wty status: existing recording and playback statistics. SPEECH_LEVEL in the log now measures speech before the electronic marker, so marker energy cannot conceal a quiet montage.
- Manual copy no longer requires the independent conversation preference, and uses the player's eye position rather than searching behind walls. Relevant fragment, learning, private owner and connection requirements remain.
- Composition uses the stable marked profile for baseline validation. Playback initialization failures handled in the existing catch return false instead of throwing; stopped playbacks explicitly release the encoder.

The montage still uses the preexisting bounded diagnostic vocabulary, source limits, acoustic alignment requirements and artificial identification. No arbitrary-text cloning, new fragment capture, external recordings, multiplayer or autonomous playback changes. The signal and whole echo distinguish output failures from incomplete word coverage; they do not certify montage intelligibility. Test in-game and compile before merging.
