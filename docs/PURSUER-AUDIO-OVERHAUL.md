# Pursuer — sound identity overhaul

Client-only audio state machine based on the synchronized Pursuer presentation. Existing V4 recoil remains unchanged. Movement cues are based on ground contact and the authored cadence (not individual GeckoLib keyframes), with alternating footfall accents, ground material and chain layers. Listening cuts active vocalizations; stalk cues are sparse. Discovery emits two restrained cues; standing, searching, running, retreat, attack and roar have their own profiles. Existing Sound Physics Remastered handles environmental reverberation when enabled.

Audio selection: optional original resource pack namespace wty_pursuer_audio with overhaul.marker, then existing V4 samples for suitable cues, then vanilla fallback events. The optional pack is not needed to start the mod with the previously required V4 pack. Sound cues are local only and do not enter AI hearing or voice capture.

Validation: compile and in-game audio audition still required. Check entry/exit per mood, repeated encounters, multiple clients, quiet stalk, blocked camera, ground type, discovery and recoil timing.
