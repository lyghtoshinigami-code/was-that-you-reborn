# THE VOICE — Phase 2 stabilization and ASR validation

This branch consolidates the Phase 2, 2.1 and 2.2 drafts without merging them.
Source review fixes contextual topic precedence, negation mismatch, weak cue handling, established-hypothesis ranking, scheduling when lexical work is exhausted, blank text fallback, and manual inference admission. No changes to recording retention, alignment, echo, VoiceCopy, permissions, or multiplayer.

## Recognition independence

Whisper base/small and Parakeet are locally installed pretrained recognizers. The mod does not fine-tune them with the player's voice. Semantic observations are separate from acoustic recognition. Do not use third-party recordings as echo/fragment material.

Use short, authorized or appropriately licensed PT-BR speech samples (e.g. consenting speakers, or a speech dataset). Keep original media and reference transcripts local and outside the repository and game. No need to route video audio into the game microphone. The benchmark sends PCM only to the existing recognition worker with alignment disabled. It does not access Minecraft saves, create a repertoire, record new audio, upload, or print transcripts.

Create an external UTF-8 CSV with columns path,group,reference; paths relative to the CSV. Anonymous groups such as speaker_a, speaker_b, speaker_c, noise, silence. Reference text should match the actual spoken words; empty for genuine nonspeech. Each input must be PCM WAV 16 kHz, mono, 16-bit, 0.2–6 seconds. Use the same clips across models. Keep speech and nonspeech separate; compare quiet audio, noise, varied speakers and accents, and different speaking speeds. Avoid personal information, music and overlapping dialogue for the first clean baseline.

Run from repo root with the existing model-specific environment, while Minecraft is closed:

```powershell
.\voice-engine\.venv\Scripts\python.exe voice-engine/benchmark_asr.py --recognizer whisper-base --manifest C:/wty-test/manifest.csv
.\voice-engine\.venv\Scripts\python.exe voice-engine/benchmark_asr.py --recognizer whisper-small --manifest C:/wty-test/manifest.csv
.\voice-engine\whisper-models\onnx-env\Scripts\python.exe voice-engine/benchmark_asr.py --recognizer parakeet --manifest C:/wty-test/manifest.csv
```

The report contains word error rate (WER), missed speech, false speech on silence, and worker errors by group. The original WER excludes failed worker responses and silence. The new wer_including_failures_percent counts missed reference words for failed workers, and coverage_percent reports the proportion of valid worker responses. Interpret together with false positives on silence. Zero errors or low WER on a tiny sample does not establish general robustness. The benchmark tests the actual worker but bypasses microphone, Voice Chat transport, segmentation and in-game scheduling; live testing is still necessary.

## Acceptance
- `./gradlew.bat clean test build` with working JDK, Gradle and dependencies.
- `./voice-engine/.venv/Scripts/python.exe -m unittest discover -s voice-engine -p "test_*.py" -v`
- Existing private-world recognition and consent tests; fresh world and backed-up existing world; check study, memory save/reload, forgetting, unavailable Qwen, and idle inference admission.
- Test meaning and generate commands, and verify the contextual learned topic rather than a neighboring cue. No generated text triggers audio.
- Compare model results only after collecting representative samples. Qwen 3.5 2B remains unchanged; the ASR comparison is separate.

This is a stabilization candidate, not a certified working build. Tests require actual execution and review before merging.

See [PHASE-2-ACCEPTANCE.md](PHASE-2-ACCEPTANCE.md) for the executed offline test results and remaining acceptance procedure.
