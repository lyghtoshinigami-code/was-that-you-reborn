# THE VOICE — Phase 2.1: Learning How to Learn

Based on Phase 2 draft commit 6ddd8501f724744f42caedbf47cd04adf85d8eb3. Main and Phase 2 branch remain unchanged. Phase 2 has no recorded GitHub Actions run; full compilation and runtime are still acceptance gates.

## Implemented initial text-only refinement
- SemanticNetwork derives dictionary links, established hypotheses and observed co-occurrence from existing bounded persisted text. No duplicate store or save-format migration. Associations are not synonym claims or world facts.
- Metacognition distinguishes dictionary, observed, tentative, established and unknown; reports review eligibility. Existing evidence-based Qwen revisions remain authoritative; this is not model retraining.
- Contextual senses: selected cues for banco, manga and achar, with abstention on conflicting cues. Not a general learned multi-sense store.
- Self-correction: explicit correction markers change the current dialogue topic; no durable world-fact claims. Existing study independently reviews hypotheses with new evidence.
- LanguageGenerator provides bounded grammar variants, structural checks and frame-specific validation. It is not a general semantic verifier or open-ended Portuguese generator.
- No changes to audio capture, waveform, fragment eligibility, storage, playback permissions, synthesis, multiplayer or Player Distinction (#1).

## Validate
`./gradlew.bat test` (Windows). New LearningHowToLearnTest exercises evidence, metacognition, senses, correction and generation; Phase 2 regressions are retained.
- `/wty memory concept ferro`: concept knowledge state and counts of relations; no raw learned content.
- `/wty test meaning banco do rio`, `/wty test meaning manga da camisa`, `/wty test meaning banco`: inspect senses and ambiguity.
- `/wty test dialogue`: try a game-topic correction; dialogue still limited to three turns.
- `/wty test meaning Onde estão as cavernas?`: inspect intended text and dry-run route.
- Existing private audio tests remain unchanged.

## Qwen decision
Retain qwen3.5:2b until measured. Run the optional local synthetic comparison with Ollama already running:
`python voice-engine/benchmark_semantics.py --model qwen3.5:2b`
Repeat --model for another installed candidate. Nineteen synthetic inputs; report purpose accuracy, invalid/error count, median and p95 end-to-end latency. Gloss quality needs human review. Benchmark uses a simplified consistent rubric rather than the exact production prompt; it is not an in-game accuracy measurement. No model is automatically downloaded or changed. Compare RAM/CPU impact and recognition contention separately, on the target hardware.

## Outstanding
General multi-sense persistence, richer contextual inference, broader grammar, evidence-based meaning equivalence, learning from user feedback across sessions, full expression routing, compiled tests and in-game validation. This is an incremental implementation, not completion of all Phase 2.1 objectives.
