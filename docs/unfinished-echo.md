# Unfinished Echo — private psychological voice
     
Five new optional voice events are part of the shared DREAD director. Nothing is enabled by default; all commands are restricted to the private singleplayer owner. The event is eligible from day 2 after a separate 6–18 minute active-play initial delay; once a voice opportunity is chosen (even if playback fails), DREAD requires another 35–120 minutes of active game time before voice is eligible again. Ordinary DREAD scheduling can lengthen this further. A pending/playing voice occupies the same optional event slot; physical encounters, dimension changes, death, sleep, disconnect, publication/LAN and consent revocation cancel it. No entity, damage, chunk loading, or background voice loop is introduced.
     
| Kind | Behavior |
| --- | --- |
| FALSE_VOICE | Quiet original fictional PT-BR utterance from a loaded walkable point behind the player, not a player-voice imitation. |
| MEMORY_ECHO | One recognized, previously spoken, authorized gameplay clip; automatically requires at least five minutes of age, or explicit pinned memory from a previous session. |
| IMPERFECT_MIMICRY | One authorized whole self-recording, with slight resampling, a short quiet pause and low gain. No word rearrangement. |
| CONTEXTUAL_SPEECH | Original local synthesis from short game-specific lines (cave, holding pickaxe, near bed, night, surface); recognized familiar game words can bias selection. Optional local Qwen chooses from validated candidates only. No transcript, account name, personal data, or microphone PCM sent to Ollama. Model timeout/busy/unavailable falls back to local candidates. |
| INTERRUPTED_SPEECH | Original fictional voice, or one authorized self-recording if original is disabled, cut before completion with a short smooth fade. |
     
## Enabling and testing
     
- `/wty dread original on` — allow fictional local synthesis; no microphone permission needed. Requires the existing eSpeak NG installation and a connected Simple Voice Chat client. The executable setting is the existing `wasthatyou.voice.espeak`. 
- `/wty consent allow` — existing owner-local listening/learning permissions. Then `/wty dread echo on` explicitly authorizes DREAD to replay the owner's short whole gameplay recordings. Speak a supported short line, e.g. “achei ferro” or “que estranho”, and wait for recognition. Parakeet/Whisper may provide only a tightly allowlisted game tag for DREAD; no general Parakeet transcript is exposed to echo selection.
- `/wty dread ollama on` — optional Qwen at the existing local endpoint, only when original is enabled. It selects one of the short game-context phrases; no cloud service.
- `/wty dread memory pin <1-4>` — explicitly save the latest eligible recognized game clip in the owner's world-local DREAD memory, up to four seconds per slot. Other/manual voice archives are not imported. Unpinned clips are session-only using the existing bounded repertoire. Pinned clips can survive a reload. Automatic replay waits at least five active-play minutes from pinning; manual tests bypass age, not consent.
- `/wty dread test false_voice`, `memory_echo`, `imperfect_mimicry`, `contextual_speech`, `interrupted_speech` — debug the individual event types. Face away from a clear area with loaded ground. Tests bypass automatic day/cooldown, reserve the optional slot, and reset the voice cooldown on acceptance. For synthesis, acceptance means queued, not guaranteed playback.
- `/wty dread` — permission/connection/archive status. `/wtydark status` — next DREAD voice opportunity.
- `/wty dread memory clear` — erase pinned DREAD memory. `/wty dread echo off` or `/wty dread off` — stop automatic echo and erase pinned memory. Original and Ollama permissions may be separately disabled. `/wty consent deny` also revokes DREAD and clears its pinned memory.
     
## Privacy and limits
     
Automatic recordings are restricted to short complete game expressions from the owner's consenting session, recognized against an allowlist. No other players, groups, third-party recordings, voice cloning, new sentences in a player's voice, or automatic fragment assembly. Speech recognition is imperfect; no recording is automatically written to the DREAD persistent archive. A dedicated receiver filter restricts playback to the owner. Recent game-expression tags prevent repetition across reloads, and the last event type is saved. Existing explicit manual voice experiments and unrelated multiplayer systems are not broadened.
     
Run the pure rules/audio tests and then a full Fabric build and actual private singleplayer playtest with Simple Voice Chat, eSpeak, optional local Ollama and recognition configured. Validate voice cancellation by moving out of range, disabling voice, sleeping, revoking consent, triggering a real encounter and opening a LAN world. No live voice session or complete Gradle compile was available for this change.
