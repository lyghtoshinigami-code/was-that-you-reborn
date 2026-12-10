# Was That You? — REBORN

## Phase 1 — THE VOICE

Independent voice-only foundation for Minecraft 1.21.1 Fabric. The private original project remains unchanged. Voice sources and tests were ported from original commit `6f4d5292c9ffa3714139cd9d48f122fd91626e0a`, preserving consent, temporary in-memory recordings, local PT-BR recognition, vocabulary, fragment assembly, spatial playback and local eSpeak synthesis.

No PRIME, COMMANDMENTS, DREAD, entity, events, combat, residences, world edits or autonomous Qwen behavioral decisions. Manual voice tests, local Qwen semantic study, bounded three-turn text dialogue and optional native ambient monologues are experimental. No physical entity or general autonomous planner. Ambient expression is off until explicitly selected and never uses another person's recordings. The original fictional synthesized voice and clearly labeled self-echo diagnostics remain separate.

### Local setup (Windows)

Use the same working JDK/Gradle environment as the old project. Java sources target Java 21; use the JDK required by the inherited Loom and Gradle versions.

```powershell
py -m venv voice-engine/.venv
.\voice-engine\.venv\Scripts\python.exe -m pip install -r voice-engine/requirements.txt
.\gradlew.bat clean build
.\gradlew.bat runClient
```

Install eSpeak NG locally and make `espeak-ng` available on PATH. Faster Whisper may need to download its configured model once. The original Python workers use local inference thereafter. Use a fresh world; do not load both mods together because their mod ID remains the same.

Enter a private survival world, connect Simple Voice Chat and use the clickable consent choices. Declining does not record voice. Consent to fragment assembly is separate. The manual voice engine is enabled at startup. Ambient speech is off until the world owner explicitly enables a separate mode; the preference is saved in that world. Authorized recording and learning may continue in the background. No raw recordings are migrated from the old project.

### Recognition model comparison

After installing Python dependencies, explicitly download the selected local model before opening the game:

```powershell
.\voice-engine\.venv\Scripts\python.exe -c "from faster_whisper import WhisperModel; WhisperModel('small', device='cpu', compute_type='int8', download_root='voice-engine/whisper-models'); print('WHISPER SMALL OK')"
.\gradlew.bat runClient -PwtyWhisperModel=small
```

The default remains `base`; the property selects `small` only for that development launch. The larger model may improve recognition but requires an in-game comparison and can be slower. Recognition remains offline after setup. A targeted filter rejects common English filler hallucinations; it is not a general language detector.

### Local language model

Install/update Ollama and download `qwen3.5:2b` using `ollama pull qwen3.5:2b`. Confirm the new model works before optionally removing the old one using `ollama rm qwen3:1.7b`. Removing that model also affects any older project that still requires it.

The Reborn uses the new model exclusively through the loopback Ollama endpoint, with structured semantic output, a 2048-token context, thinking disabled, and a shared inference admission budget. Study runs when recognition has been idle and enough observations exist; it does not play audio. `/wtylanguage study` requests a study when eligible; `/wtylanguage status` shows the model and study counters. If Ollama is unavailable, recognition and rule-based vocabulary still work; model hypotheses are not treated as proven meanings. No external model fallback.

### Natural speech and voice acceptance tests

For the experimental Parakeet installation already configured locally:

```powershell
.\gradlew.bat test
.\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_*.py" -v
.\gradlew.bat runClient -PwtyRecognizer=parakeet
```

Speak ordinary Portuguese during gameplay. No deliberate isolated-word drill is required for text learning or whole-recording replay. Test the independent stages:
- `/wtylanguage status`: check recognized observations and dictionary coverage.
- `/wtyecho status`: check accepted recordings and recognized recordings separately from audio words.
- `/wtyecho recognized`: explicitly replay a recognized recording of your own voice, unchanged in wording and labeled as an echo.
- `/wtyvoice express preview`: native sentence generation without audio.
- `/wtytalk test`: up to three spoken-input/text-output dialogue turns with limited topic memory.
- `/wtyvoice ambient text`: opt-in ambient text monologues; `/wtyvoice ambient original` uses the fictional synthesized voice instead. `/wtyvoice ambient off` disables them.

The private fragment test can now use approximate continuous-speech token intervals, but only a finite vocabulary shared by the native fictional monologue frames. Candidates require transcript/token spelling agreement and bounded non-overlapping times. The montage is explicitly labeled and artificially processed; token timestamps do not prove acoustic word boundaries. Short two-word native frames reduce the required coverage. Check `continuous_candidates`, `validated`, and `FRAGMENTS_INDEXED` in the local log; then test `/wtyvoice express`. This is experimental and requires listening validation. Full voice cloning, arbitrary new utterances in real people's voices and third-party impersonation are not part of this implementation. Do not report those as working based on text-recognition metrics. Whole recordings and replay metadata are cleared on disconnect or consent revocation; no raw audio files or new external services are required.

### Smoke tests

- `/wtyvoice status` — voice runtime.
- `/wtyvoice test` — bundled spatial WAV.
- `/wtyvoice synth` — local fictional synthesis.
- `/wtyecho status` and `/wtyecho test` — captured self-echo.
- `/wtylanguage status` — recognition and learning counters.
- `/wtyecho compose test` — consented fragment assembly when enough source words exist.
- `/wtyvoiceconsent deny` — revoke capture and replay.
- `/wtyvoice off` — disable the synthesis engine and stop active playback.
- `/wtyvoiceconsent notice` — reopen consent choices.

### Useful speech memory

The original temporary FIFO remains capped at 20 minutes of captured audio. An optional, separately authorized session archive has a limit of 48 distinct short expressions, six per functional section and 120 seconds of additional PCM. Promotion requires two accepted recognitions of the same eligible phrase (or spoken word) and uses the existing private-world consent and restricted Portuguese vocabulary. Sections include calls, invitations, questions, warnings, discovery, waiting, reactions, greetings, agreement, refusals, descriptions, objects, actions and unclassified vocabulary. The classification is a heuristic, not proof of meaning.

The archive survives FIFO eviction and can preserve aligned word fragments for composition if fragment consent is enabled. Only actual successful playback starts refresh usage, including the exact source clips used in successful compositions. Frequency, usage and recency determine replacements. Thirty minutes without hearing or using an archived expression expires its retained audio. The persistent text lexicon forgets items after 256 subsequent accepted observations without hearing or using them; old save formats remain compatible. The archive is RAM-only and clears on disconnect or revocation. No automatic speech, no raw audio on disk, no multiplayer voice replay. Long recordings are not promoted as independent audio words; isolated words can be promoted and validated fragments can survive within useful retained phrases.

- `/wtyvoiceconsent important_notice` — show consent choices (automatically offered in a private world after language authorization).
- `/wtyecho important status` — counts and categories.
- `/wtyecho important list` — explicitly inspect recognized retained short phrases; the game may log them, so do not share logs containing private speech.
- `/wtyecho important play invite` — manually play a useful invitation; replace `invite` with another category such as `question`, `description`, `wait`, `object`, or `other`.
- `/wtyecho important clear` — clear this archive without deleting the temporary FIFO.
- `/wtyvoiceconsent important_off` — revoke archive permission and clear it.

### Archive test

Authorize language and the new archive, then say a short phrase such as “vem aqui” at least twice in distinct accepted captures (leave enough time for the five-second recognition cadence and the local worker). Inspect status and list; play the invitation manually. Confirm old recordings leave the temporary FIFO while important ones remain, expiration releases unused entries, and revocation stops archive playback. No guarantee of a promotion until the recognizer actually accepts both samples. The new tests cover these policies at source level; full Gradle and in-game verification remain required.

### Verification gate

All migrated Java tests and Python worker tests must pass. Confirm silence without playback commands, spatial playback, manual synthesis, actual recognition and authorized fragment quality in the client before adding a body. Restart and test consent persistence, refusal, disconnect, revocation and missing dependencies. Source migration is not proof of compilation or gameplay. No raw clips or transcripts should be shared in reports.

```powershell
.\gradlew.bat test
.\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_*.py" -v
```

### THE VOICE — REFINEMENT / R1

Preserved the in-game validated source baseline in `the-voice-validated-baseline`. Text memory now accepts up to 2048 bounded entries in the existing save format. Consistent learned definitions deserve retention even when intent remains unknown. Native text dialogue distinguishes common implicit questions, negative statements, tentative reports and simple contrast clauses. These are bounded heuristics, not a complete Portuguese parser or confirmed world facts. Existing private, clearly labeled artificial audio tests are unchanged. Test with `./gradlew.bat test` and `/wtytalk test`; real-game validation is still required.

### THE VOICE — REFINEMENT / R2

`/wtylanguage status` now includes a rolling 128-result recognition window (accepted, empty, filtered, failed; p50/p95 of accepted end-to-end recognition latency). These are not FPS or recognition-accuracy measurements. Invalid linguistic observations no longer inflate accepted counts or unnecessarily dirty the text save. Text memory applies its capacity limit once per utterance, protecting the current batch. Dialogue diagnostics expose only intent and certainty categories. No changes to the copied-voice waveform, extraction or assembly path.

### THE VOICE — REFINEMENT / R3

Explicit private composition diagnostics now have a marked normal profile and a 1-in-5 intentional electronic dropout profile. Every composition retains its existing artificial effect and adds a short electronic identifier. Silence is rejected before playback; profile and sample count are logged without audio. No changes to word extraction, timing, grammar coverage, or recorded-voice similarity. The dropout is a fictional malfunction, not evidence of failed recognition. Test with `/wtyvoice express` and inspect `COMPOSITION_EFFECT`. Real-game listening tests still required.

### THE VOICE — REFINEMENT / R4

The R3 deliberate dropout could overlap a syllable. Both profiles now preserve the already processed speech region; the intermittent malfunction affects only the electronic marker. The existing artificial speech effect and explicit private labeling are preserved. If a montage contains an incomplete word, `/wtyecho compose reject` stops composition playback and clears the session fragment index (all indexed audio words, not only the latest phrase). Text vocabulary and whole-recording repertoire are unaffected. This does not reconstruct syllables missing from source spans or change continuous-speech extraction. Rebuild the diagnostic vocabulary through authorized normal gameplay. Verify the new regression test and the real-game result before further audio changes.
