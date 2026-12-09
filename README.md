# Was That You? — REBORN

## Phase 1 — THE VOICE

Independent voice-only foundation for Minecraft 1.21.1 Fabric. The private original project remains unchanged. Voice sources and tests were ported from original commit `6f4d5292c9ffa3714139cd9d48f122fd91626e0a`, preserving consent, temporary in-memory recordings, local PT-BR recognition, vocabulary, fragment assembly, spatial playback and local eSpeak synthesis.

No PRIME, COMMANDMENTS, DREAD, entity, events, combat, residences, world edits or automatic Qwen calls. The voice runtime is command-driven only; it has no spontaneous speech or echo scheduler. No claim of physical presence or autonomous conversation. General model-driven generation, semantic study scheduling and dialogue are not connected yet.

### Local setup (Windows)

Use the same working JDK/Gradle environment as the old project. Java sources target Java 21; use the JDK required by the inherited Loom and Gradle versions.

```powershell
py -m venv voice-engine/.venv
.\voice-engine\.venv\Scripts\python.exe -m pip install -r voice-engine/requirements.txt
.\gradlew.bat clean build
.\gradlew.bat runClient
```

Install eSpeak NG locally and make `espeak-ng` available on PATH. Faster Whisper may need to download its configured model once. The original Python workers use local inference thereafter. Use a fresh world; do not load both mods together because their mod ID remains the same.

Enter a private survival world, connect Simple Voice Chat and use the clickable consent choices. Declining does not record voice. Consent to fragment assembly is separate. The manual voice engine is enabled at startup, but remains silent until a playback command is issued. Authorized recording and learning may continue in the background. No raw recordings are migrated from the old project.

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

### Verification gate

All migrated Java tests and Python worker tests must pass. Confirm silence without playback commands, spatial playback, manual synthesis, actual recognition and authorized fragment quality in the client before adding a body. Restart and test consent persistence, refusal, disconnect, revocation and missing dependencies. Source migration is not proof of compilation or gameplay. No raw clips or transcripts should be shared in reports.

```powershell
.\gradlew.bat test
.\voice-engine\.venv\Scripts\python.exe -m unittest discover -s voice-engine -p "test_*.py" -v
```
