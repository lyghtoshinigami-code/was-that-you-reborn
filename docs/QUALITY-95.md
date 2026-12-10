# THE VOICE — Quality target 95 / 5

The target is at least 95% correct understanding and appropriate sentence realization, with no more than 5% errors. This is an acceptance target, NOT an achieved measurement.

## Language
Use an independently reviewed holdout of at least 100 unique cases; preferably substantially more, balanced across intent, ambiguity, negation, unseen paraphrases, corrections, multi-turn context and grammar. Do not tune on the final holdout. Store review CSV outside the repo; header:
case_id,group,outcome,intent,meaning,context,grammar,appropriate

Each valid answered case receives 0 or 1 on each axis from a human reviewer using the original scenario and expected interpretation. Correct means every axis passes. Abstention and unreviewed are not correct; count all eligible cases, including failed model requests. For abstain/unreviewed leave axes blank. Do not count the generating Qwen's own verdict as independent evaluation. Distinguish genuine correct clarification from generic evasion: a clarification can pass only if appropriate to the actual test case. The scorer reports all denominators and per-group success; any failing group prevents approval. The Wilson lower bound illustrates uncertainty, not a guaranteed 95% population accuracy. Synthetic native regression suites and simulated replies are not holdout measurements.

## ASR
Use existing isolated benchmark with licensed/authorized samples only, separate from the mod's voice repertoire. Target WER including failed worker responses <=5% for each speech group; at least three speech groups and 1,000 reference words in the report, at least ten nonspeech clips in a silence group, no worker errors or false speech. A narrow corpus cannot guarantee this rate in gameplay. Evaluate different speakers and difficult audio separately. Use identical holdout for model comparisons and retain a fresh final holdout. The benchmark bypasses game capture/transport.

## Run
python -m unittest discover -s voice-engine -p test_quality_gate.py -v
python voice-engine/quality_gate.py C:/wty-test/review.csv --asr-report C:/wty-test/asr.json

Without --asr-report the script only evaluates text. Nonpassing gate exits 2. Do not mistake a passing text-only gate for overall readiness.

## Code refinements
Native responses now preserve topics in discovery and tentative statements, distinguish invitations from calls, improve grammar and preserve reported rather than asserted facts. Free-text diagnostics provide polarity and surface form to Qwen and reject missing topics in relevant frames. No audio generation or permissions changed. Qwen 3.5 2B remains default. If real measurements miss the threshold, analyze the failed axes before changing models. No new compiled Java, real Qwen, speech or in-game results have been obtained for this change.
