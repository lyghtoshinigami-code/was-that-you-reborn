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

The Reborn uses the new model exclusively through the loopback Ollama endpoint, with structured semantic output, a 2048-token context, thinking disabled, and a shared inference admission budget. Study runs when recognition has been idle and enough observations exist; it does not play audio. Studies run automatically when eligible; `/wty status` shows the model and study counters. If Ollama is unavailable, recognition and rule-based vocabulary still work; model hypotheses are not treated as proven meanings. No external model fallback.

### Commands and acceptance tests

```powershell
.\gradlew.bat test
.\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_*.py" -v
.\gradlew.bat runClient -PwtyRecognizer=parakeet
```

All active commands are under `/wty`. Speak normally after granting separate world-local consent; recognition, learning and eligible studies run automatically.

| Command | Purpose |
|---|---|
| `/wty` | Help |
| `/wty status` | Voice, echo, language and ambient diagnostics |
| `/wty test` | Labeled private montage: existing everyday/attention diagnostics, then native expression |
| `/wty test echo` | Labeled whole-recording self-echo |
| `/wty test dialogue` | Three-turn spoken-input/text-output dialogue |
| `/wty test preview` | Text-only native expression |
| `/wty test original` | Separate fictional synthesized voice |
| `/wty cancel` | Cancel current dialogue/playback |
| `/wty memory words` | Inspect learned text (may appear in logs) |
| `/wty memory forget` | Erase learned text and disable learning |
| `/wty memory archive` | Archive counters |
| `/wty ambient text/original/off` | Opt-in ambient mode |
| `/wty consent` | Reopen clickable consent choices |
| `/wty consent allow/deny` | Authorize/revoke capture, learning and talk |
| `/wty consent fragments on/off` | Separate montage permission |
| `/wty consent archive on/off` | Separate archive permission |

Old standalone listener/transcription prototypes are no longer initialized or registered. Real-game listening validation is required; approximate fragment timestamps do not establish acoustic word completeness. No change to the current audio pipeline.

### Useful speech memory

The original temporary FIFO remains capped at 20 minutes of captured audio. An optional, separately authorized session archive has a limit of 48 distinct short expressions, six per functional section and 120 seconds of additional PCM. Promotion requires two accepted recognitions of the same eligible phrase (or spoken word) and uses the existing private-world consent and restricted Portuguese vocabulary. Sections include calls, invitations, questions, warnings, discovery, waiting, reactions, greetings, agreement, refusals, descriptions, objects, actions and unclassified vocabulary. The classification is a heuristic, not proof of meaning.

The archive survives FIFO eviction and can preserve aligned word fragments for composition if fragment consent is enabled. Only actual successful playback starts refresh usage, including the exact source clips used in successful compositions. Frequency, usage and recency determine replacements. Thirty minutes without hearing or using an archived expression expires its retained audio. The persistent text lexicon forgets items after 256 subsequent accepted observations without hearing or using them; old save formats remain compatible. The archive is RAM-only and clears on disconnect or revocation. No automatic speech, no raw audio on disk, no multiplayer voice replay. Long recordings are not promoted as independent audio words; isolated words can be promoted and validated fragments can survive within useful retained phrases.

Inspect archive counts with `/wty memory archive`. Revoke and clear it with `/wty consent archive off`. The automatic archive policy remains unchanged; category playback commands are retired.

### Verification gate

All migrated Java tests and Python worker tests must pass. Confirm silence without playback commands, spatial playback, manual synthesis, actual recognition and authorized fragment quality in the client before adding a body. Restart and test consent persistence, refusal, disconnect, revocation and missing dependencies. Source migration is not proof of compilation or gameplay. No raw clips or transcripts should be shared in reports.

```powershell
.\gradlew.bat test
.\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_*.py" -v
```

### THE VOICE — REFINEMENT / R1

Preserved the in-game validated source baseline in `the-voice-validated-baseline`. Text memory now accepts up to 2048 bounded entries in the existing save format. Consistent learned definitions deserve retention even when intent remains unknown. Native text dialogue distinguishes common implicit questions, negative statements, tentative reports and simple contrast clauses. These are bounded heuristics, not a complete Portuguese parser or confirmed world facts. Existing private, clearly labeled artificial audio tests are unchanged. Test with `./gradlew.bat test` and `/wty test dialogue`; real-game validation is still required.

### THE VOICE — REFINEMENT / R2

`/wty status` now includes a rolling 128-result recognition window (accepted, empty, filtered, failed; p50/p95 of accepted end-to-end recognition latency). These are not FPS or recognition-accuracy measurements. Invalid linguistic observations no longer inflate accepted counts or unnecessarily dirty the text save. Text memory applies its capacity limit once per utterance, protecting the current batch. Dialogue diagnostics expose only intent and certainty categories. No changes to the copied-voice waveform, extraction or assembly path.

### THE VOICE — REFINEMENT / R3

Explicit private composition diagnostics now have a marked normal profile and a 1-in-5 intentional electronic dropout profile. Every composition retains its existing artificial effect and adds a short electronic identifier. Silence is rejected before playback; profile and sample count are logged without audio. No changes to word extraction, timing, grammar coverage, or recorded-voice similarity. The dropout is a fictional malfunction, not evidence of failed recognition. Test with `/wty test` and inspect `COMPOSITION_EFFECT`. Real-game listening tests still required.

### THE VOICE — REFINEMENT / R4

The R3 deliberate dropout could overlap a syllable. Both profiles now preserve the already processed speech region; the intermittent malfunction affects only the electronic marker. The existing artificial speech effect and explicit private labeling are preserved. This does not reconstruct syllables missing from source spans or change continuous-speech extraction. Verify the new regression test and the real-game result before further audio changes.

### Everyday expression diagnostics

The same `/wty test` now considers existing short attention calls first, then existing everyday greetings and reactions, and finally the native comprehension grammar. It still requires complete available indexed words from distinct sources and explicit private montage permission. No change to recognizer, word extraction, audio vocabulary allowlist, original synthesized voice, ambient behavior or consent. No arbitrary sentence generation; some everyday lines may remain unavailable under the current recognizer and existing audio coverage.

### Private voice diagnostic refinement

`/wty test` checks existing everyday, native and other fixed diagnostic candidates for complete available coverage. It prefers unused expressions but reuses an eligible phrase when no fresh one is available. If no montage is possible, it can replay a separately labeled complete recognized self-recording; if none exists, it reports only that no expression is available, without a missing-word prompt. Explicit private composition diagnostics omit the legacy continuous tremolo and echo overlay while retaining an audible electronic identifier, existing gaps, source bounds and occasional marker malfunction. Autonomous composition and the original fictional synthesized voice are unchanged. No expansion of extraction, timing, arbitrary utterance generation, third-party delivery or permissions. Syllable completeness still requires real-game evaluation.

### Playback and recognition diagnostics

The complete labeled montage is metered (peak, RMS, clipped samples), and the final PCM is peak-capped without boosting quiet material. `/wty status` displays the last composition level. Malformed recognizer replies are failures; explicit no-speech and low-confidence replies cannot become accepted text. Duplicate index references are ignored and FIFO evictions release stale reverse-index entries. The existing six-alternative FIFO remains; no acoustic quality ranking or improved word extraction is introduced. Java and in-game verification required.

### Incremental semantic review

New recognized text occurrences update frequency and observed context. Unknown linguistic hypotheses are eligible for review after two additional observations while uncertain, or four after a consistent meaning. The scheduler prefers new evidence and distinct contexts, selects at most three existing short textual examples, and rejects revision attempts without new observations. `/wty status` reports pending reviews. The local model receives only bounded text evidence and a new-occurrence count, not a previous answer or audio. Dictionary definitions remain unchanged; this is revisable language memory, not model retraining, acoustic sample replacement, or voice imitation. No save format changes. Validate with the existing Java tests.

### Expression fallback

`/wty test` no longer automatically replays the player's recordings. When the private montage has no eligible complete expression, and the required permissions remain active, it requests a separately identified, entirely original synthesized line. No hybrid of player fragments and TTS. `/wty test echo` remains the explicit self-replay diagnostic. Blocked or busy montage requests do not trigger fallback. Existing per-world saved consent and ambient preferences remain unchanged.

### Alternating diagnostic expressions

Repeated `/wty test` invocations alternate an existing labeled artificial montage and a separately labeled complete original synthesized expression. After a montage starts, the next eligible invocation requests a synthesized line; unavailable montage coverage also falls back to original synthesis. No automatic whole-recording echo, hybrid word-level synthesis, new capture, expanded vocabulary, or new commands. Alternation resets on world lifecycle boundaries. Busy and permission checks remain active. `/wty test echo` is still a separate explicit replay.

### Long-term important vocabulary guide

The existing world-local textual memory reserves up to 12 learned words or short expressions in each of seven sections (maximum 84): contact/greetings, responses, questions, reactions, orientation, game actions, and game environment. Promotion requires at least three distinct accepted text observations. Selection is limited to curated ordinary terms and dictionary-supported roles; rank uses observed frequency, context diversity, then recency. This keeps useful entries from normal expiry and capacity eviction while they remain among their section's best candidates. Unknown or uncertain text is not promoted, and sensitive-input filters remain active. Counts and meanings persist in the existing save format; the sections are derived on load. `/wty memory archive` shows this textual vocabulary by section alongside the separate session-only audio archive if authorized. `/wty memory forget` clears the textual memory. No new persistent recordings, fragment bank, or permissions. Text filters are not a guarantee against storing sensitive material; avoid speaking personal information.

### Learning-first phase

Supersedes previous diagnostic alternation and three-observation promotion descriptions. Original synthetic playback is paused globally for this phase, including automatic fallback and ambient original audio; text preview remains. `/wty test` only requests the existing private labeled montage and reports unavailable coverage without echo or synthesis. Known important vocabulary is eligible from its first accepted textual observation, with curated core terms prioritized inside long utterances and within each section. This is textual memory, not a persistent or quality-ranked recording bank. Semantic study checks idle conditions after eight seconds of audio inactivity, every forty world ticks, with twenty-five-second admission spacing and existing failure backoff and CPU budget. No capture permission changes. Test locally.

### Authorized startup and input diagnostics

After explicit consent, the runtime tries to restore immediately if the private voice connection is ready. Pending restoration is checked every five world ticks rather than twenty; established sessions retain the existing periodic revalidation. No capture before consent. `/wty status` now displays received whole-clip PCM peak, RMS and clipping, and session aggregate RMS/clipping counts. Measurements are reset when the session ends, do not change or rank recordings, and cannot establish intelligibility or microphone clipping before processing. No persistent PCM or fragment replacement was added.

### Optional local whole-recording archive

Separate from the temporary word/fragment repertoire. Explicit opt-in: `/wty consent archive local on`. Once a recording has been recognized in a private solo session, `/wty memory archive save 1` manually copies the most recent complete recognized recording into one of six slots (1–6). Each slot holds at most six seconds of 16 kHz PCM, maximum 36 seconds/1,152,000 raw PCM bytes across six slots. Saving to an occupied slot replaces it by explicit user choice. Silent/very quiet or heavily clipped signals are rejected; the meter reports signal level, not intelligibility. `/wty memory archive play 1` plays that intact recording with the existing echo effect and an explicit label. `/wty memory archive` shows occupied slots and levels. `/wty memory archive clear` clears the archive; `/wty consent archive local off` revokes and clears; revoking voice/learning also clears. Deletion is persisted at the next world save; existing backups are unaffected. Data is owner-specific NBT inside the local world save, not encrypted or inaccessible to other processes or world copies. No uploads, automatic persistence, per-word selection, assembly, or access by the fragment index. Synthetic speech remains paused.

### Optional RAM-only whole utterance cache (separate process)

On Windows PowerShell from the repository root:
```powershell
$env:WTY_RAM_KEY = [guid]::NewGuid().ToString("N")
Start-Process -FilePath ".\voice-engine\.venv\Scripts\python.exe" -ArgumentList "voice-engine/ram_archive.py" -WorkingDirectory (Get-Location).Path
.\gradlew.bat runClient -PwtyRecognizer=parakeet
```
Keep this PowerShell session (and its key) for subsequent Minecraft launches. Keep the visible auxiliary process open. Do not generate a new key unless restarting the auxiliary process. In the private world, authorize once with `/wty consent archive ram on`. Only accepted complete utterances from six fixed categories are admitted, first eligible recording per category: return, greeting, discovery, uncertainty, reaction, farewell. The helper stores no words, transcripts, fragment indexes, audio files, or audio in logs. It binds only to 127.0.0.1, requires the session key, isolates up to four world/owner identifiers, and caps each at six clips of at most six seconds (4,608,000 raw PCM bytes total). Recognition uses the existing bounded worker; automatic admission uses a separate single-flight worker and drops excess work. No acoustic ranking or automatic replacement. The existing in-game fragment repertoire is unchanged and is still cleared when the game closes. The new cache is not available to composition or autonomous events; use `/wty memory ram` to inspect, `/wty memory ram play 1` (1–6) for marked whole-recording playback, and `/wty memory ram clear` to delete. Revoking with `/wty consent archive ram off` disables playback and attempts to clear the helper; if the helper cannot be reached, close its window to clear it. Restarting Minecraft alone leaves the helper alive; closing it or shutting down the computer drops the cache. No deliberate audio writes to disk, but OS paging/hibernation may store memory contents. The prior manual disk archive is separate and unchanged. No new service is installed or started silently.

Python tests: ` .\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_ram_archive.py" -v `.

### Stability refinement

Recognition now keeps a pending-result gate until the server-thread callback completes, including stale-session invalidation on clear. Semantic study can resume from saved text after joining, with an initial eight-second delay and the existing idle/CPU budget; no new audio is required. /wty status reports the optional RAM helper's configuration, worker and last request outcome without a synchronous HTTP request. Late capture callbacks recheck active session/learning permissions. No changes to fragment retention, segmentation, composition sound or synthesis.
