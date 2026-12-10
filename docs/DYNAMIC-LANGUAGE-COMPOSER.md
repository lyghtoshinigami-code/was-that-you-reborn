# Dynamic Language Composer — Phase 2 stabilization

Original PT-BR text generation with a semantic frame and bounded learned vocabulary. No audio capture, new montage, speech synthesis, or playback permissions are added.

## Flow
1. Native VoiceMind determines a bounded goal, topic, certainty and polarity.
2. Snapshot up to five established relevant learned expressions, with meanings. Only observed expressions matching the input and established contextual/lexical hypotheses qualify. Ambiguous/tentative contextual interpretations are excluded. No whole transcript or audio is sent to the composer; local lexical privacy filters are imperfect.
3. Qwen generates a short original text, not limited to the native response list.
4. Structural validation checks schema, length, relevant topic and declared goal. A separate call to the same model evaluates intent, grammar, meaning, context and grounding. This is an experimental review, not independent proof.
5. If rejected, one reformulation is permitted, with a bounded reason code. At most two proposals and two reviews. If the model is unavailable or the revision fails, return a labeled native fallback or unavailable state. Cancel/revoke/replace invalidates pending results.
6. Output is chat text only. No generated text is sent to VoiceCopy. Existing private, identified audio diagnostics remain separate.

## Test
- /wty test compose Onde fica a caverna?
- /wty test generate Onde fica a caverna? (same diagnostic)
- /wty test meaning <phrase> (existing native interpretation and bounded availability preview)
- /wty test copy (existing audio-only diagnostic)
- /wty cancel (invalidates pending text result)

GENERATED is a model-reviewed original proposal, NATIVE_FALLBACK is explicitly not a successful free-generation case, UNAVAILABLE means no response, CANCELLED suppresses stale results. Compare independently on the QUALITY-95 held-out rubric; don't use the model's self-review as the 95% metric. A valid fallback may still be a correct conversational answer but must be scored separately for free-generation coverage.

New JUnit regressions cover vocabulary snapshot, original generation outside fixed templates, semantic revision, fallback, invalid topic, malformed review and stale sessions. They require compilation and have not been executed here. Qwen 3.5 2B unchanged. Native interpretation, general learned-word use and actual model grammar accuracy remain limited/unvalidated; no arbitrary spoken voice-copy integration.
