# THE VOICE 2.2 — Generalized Language Learning

Base: Phase 2.1 (89a3dbbdb35c195b50e0aaffdbf6706b3bd565f0). Main and previous branches remain untouched.

- Remove word-specific polysemy rules and fixed ambiguity lists introduced in 2.1.
- ContextualKnowledge studies observed short examples with Qwen on alternating idle cycles; one shared inference budget and stale-session checks. Up to 256 contextual hypotheses, six per word. Distinct contexts can retain different meanings; independent new observations are required for review. Conflicting interpretations cause abstention. Exact gloss agreement and lexical cue overlap remain approximations, not general semantic equivalence.
- Persist contextual hypotheses with existing owner-local text data, under an optional version-2 field. Old saves load normally; older binaries may discard the new optional field when saving, so back up the world before downgrading. Eviction and forget remove dependent hypotheses.
- Native VoiceMind consumes established contextual meanings when they map to a dictionary topic. Metacognition reports ambiguity and contextual evidence. Unknown contexts do not become facts.
- Experimental free generation: /wty test generate <short in-game phrase> uses a structured frame, not the raw input. Local Qwen proposes original text and a second model call reviews grammar, goal and grounding. Rejected or unavailable proposals produce no generated line. Same-model review is not proof of correctness. This command is text-only and does not drive audio or autonomous dialogue.
- VoiceEcho, VoiceCopy, synthesis pause, RAM handling, permissions and multiplayer restrictions remain unchanged. Player Distinction remains issue #1.

## Test
Run gradlew.bat test. Phase 2, 2.1 and 2.2 tests are inherited. New regressions use a synthetic unknown expression to test generalization, separate context meanings, fresh observations, ambiguity and persistence. Run /wty memory concept <word>, /wty test meaning <phrase>, and /wty test generate <phrase> in the private authorized test world. Existing recognition, playback and revocation checks remain required.

## Limitations
No full compiled/in-game verification recorded at implementation time. Qwen 3.5 2B unchanged; benchmark before switching. Contextual meaning retrieval uses shared words, not embeddings or general semantic similarity. Multiple hypotheses are stored, but learned context generalization to entirely different vocabulary and unrestricted grammatical dialogue remain incomplete. Free generation is manually invoked and experimental; no automatic playback. 
