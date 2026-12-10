# Fictional audio comparison

Manual private diagnostics, not a change to recorded VoiceCopy.

- /wty test fictional Hoje quero conhecer outro lugar.
  Synthesizes each word using the fixed local PT-BR eSpeak voice and assembles the results. Repeated words use a temporary per-request synthetic cache.
- /wty test tts Hoje quero conhecer outro lugar.
  Synthesizes the entire same sentence as the reference.
- /wty test copy remains the existing bounded private recorded-fragment diagnostic.
- /wty test signal remains the transport check.

The new commands accept short original phrases (up to eight words and six seconds of resulting audio). Both use the shared FirstWords worker, audible electronic identification, private-owner playback scope, session invalidation and cancellation checks. No recordings, microphone data or learned human voice fragments enter the new path. The synthetic scope does not enable autonomous speech. Local eSpeak NG and Simple Voice Chat must be available. The existing eSpeak artificial voice effect is preserved. Individual words can sound separated or exceed the duration limit; whole-sentence TTS is the comparison reference, not a silent substitute for the recorded-fragment path.

Added Java regression tests; no full compilation or in-game audio validation performed in this turn. This does not implement unrestricted recombination of a real person's voice.
