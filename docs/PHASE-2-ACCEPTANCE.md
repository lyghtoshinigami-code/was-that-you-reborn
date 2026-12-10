# THE VOICE — Phase 2 acceptance procedure

Scope: Phase 2, 2.1, 2.2 stabilization. No audio/permission changes, no new game mechanics. Main is unchanged. Build remains deferred until its actual error is available.

## Tests executed during review

- Python 3.13: 10/10 tests passed (test_benchmark_asr.py, test_asr_acceptance.py, test_semantic_benchmark.py) on local copies matching Git blob hashes. These exercise scoring, input boundaries, mocked replies, transport failures, and corpus integrity; they are NOT measured ASR or Qwen accuracy.
- Java 21: standalone probe of the original InferenceBudget.java (blob 04bb4ee3ba87564dd605132ef9fa9172f65f089b). Exclusive admission, timeout, recovery and stale lease behavior passed; 2,400 concurrent acquisition attempts, 824 admitted in that run, zero overlapping leases. This is not a Gradle/Minecraft compilation or proof of whole-runtime performance.
- GitHub CI previously failed both jobs and returned no step details or log blobs (404); do not infer the cause.
- New Java JUnit suites have not been run in the actual Fabric environment: native language matrix (240 inputs, 20 subjects x 12 patterns), 9 model-failure scenarios plus successful review, memory capacity and malformed-save checks, semantic JSON, and concurrency. Matrix examples are synthetic and exercise bounded native patterns, not real speech or generalization accuracy.

## Sequence for the next machine test

1. Back up existing world; start with a separate private test world. Check JDK/Gradle and run full build/tests once ready. Do not install an unverified build over a valuable save.
2. Run offline scoring tests:
   - python -m unittest discover -s voice-engine -p test_benchmark_asr.py -v
   - python -m unittest discover -s voice-engine -p test_asr_acceptance.py -v
   - python -m unittest discover -s voice-engine -p test_semantic_benchmark.py -v
3. With Ollama running locally, compare the existing installed Qwen on synthetic examples:
   - python voice-engine/benchmark_semantics.py --model qwen3.5:2b --suite extended
   - 103 cases across 14 intent categories. Record accuracy including invalid responses, per-intent breakdown, median/p95 latency, and manually review gloss correctness. This is a simplified test rubric; production prompts and ambiguous utterances can differ. Keep the same settings and corpus when comparing another installed model.
4. Run the ASR benchmark as described in ASR-VALIDATION.md, using authorized/licensed samples and different speakers, no fragment/echo learning. Compare identical clips and aggregate WER including failures, coverage and false speech on silence. No voice recordings or reference transcripts committed.
5. In the game, run /wty status, /wty test meaning <phrase>, /wty memory concept <word>, /wty test dialogue, /wty test generate <phrase>. Verify native fallback when Qwen is unavailable; restore service; study resumes. Observe several novel expressions with consent, restart, verify preservation and then test forgetting in a disposable world. Check existing labeled private diagnostics separately, without introducing third-party audio.
6. Check sustained tick performance, CPU/RAM usage, recognition queue skips and latency under real play. Compare to baseline on identical hardware, while recognition and semantic study alternate. Verify no pending results are accepted after disconnect or revocation; check consent and deletion.

## Suggested acceptance targets (not measured)

- All automated tests pass.
- Clean speech: WER including failures <= 10% on a sufficiently varied held-out set; report by speaker, not only average; 100% worker coverage in controlled runs.
- Qwen: >=85% intent accuracy on the synthetic extended suite, separately reviewed gloss quality; >=90% of reviewed generated sentences coherent and grounded, with zero known invalid-action or invented-world-fact acceptance in the test set.
- No false speech on the selected silent fixtures; test noise separately.
- All persistence/forget/revocation checks pass. No audio output from text diagnostics.
- Performance no unacceptable tick stalls or queue growth relative to baseline; report latency/CPU/RAM rather than claim hardware-independent guarantees.

The numerical targets are provisional, not measured results. The isolated benchmark bypasses Voice Chat transport, real game segmentation, and the full Minecraft scheduler. Actual audio quality, model accuracy, Fabric compilation and long in-game runs remain outstanding. Qwen 3.5 2B unchanged.
