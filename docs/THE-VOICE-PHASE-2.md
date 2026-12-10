# THE VOICE — Phase 2: The Meaning of Words (initial integration)

Base: 06184e8059239e8597102155e79d4a314cd65a23. The main branch and validated baseline are unchanged.

## Responsibilities

- VoiceMind: text comprehension, bounded contextual referents, certainty, communicative goal and grammar. Recognizes selected colloquial forms, contrast, questions, negation and the discovery/opinion distinction; uses the existing native dictionary and established learned meanings. Produces several short original text realizations and avoids recently used alternatives in the dialogue session.
- VoiceEcho: existing complete recognized-utterance playback and selection. No change to recording ownership, retention, effects, or playback consent.
- VoiceCopy: explicit facade for the existing fragment diagnostic; the current fragment engine remains inside VoiceEcho for compatibility. No extension of recording eligibility or waveform handling.
- ExpressionManager: chooses a textual goal realization separately from playback availability. For equivalent alternatives, plans a fresh complete utterance, otherwise complete allowed fragment coverage, otherwise silence. The new diagnostic only previews the route; it does not play it. A missing audio realization does not erase intended text.

## Verify locally

Run `./gradlew.bat test` and the existing Python worker tests. Then launch as before, in an authorized private solo world.

- `/wty test dialogue`: existing three-turn spoken-input/text-output dialogue, now powered by VoiceMind. Try “Achei uma caverna”, then “Onde fica?”; check context without fabricated location.
- `/wty test meaning Acho que tem ferro`: expect opinion/tentative, not discovery.
- `/wty test meaning Não encontrei ferro`: expect negation, not discovery.
- `/wty test meaning Onde estão as cavernas?`: expect question and plural agreement. The output reports the intended text and available route without playing audio.
- `/wty test echo`: existing labeled integral self-echo.
- `/wty test`: existing labeled fragment diagnostic through VoiceCopy.
- `/wty status`: existing metrics; verify recognition and semantic study continue.

## Remaining acceptance gates

Full multi-sense semantic storage, open-ended grammar and semantic generalization, actual acoustics/segmentation quality, independent VoiceCopy internals, automatic application of route decisions to audio, and dedicated-server compatibility are not complete. The current integration uses bounded native heuristics, not unrestricted Qwen sentence generation. Qwen's existing semantic study continues unchanged. Parakeet arbitrary composition remains blocked. No entity, world edits, audio retention expansion or synthesized fallback.

Player Distinction is tracked separately in [issue #1](https://github.com/lyghtoshinigami-code/was-that-you-reborn/issues/1); preserve explicit consent, distinct source/recipient, marked fictional playback and intentional self-echo.
