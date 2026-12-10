# DARK TERROR — scattered audio and original asset roadmap

The 40-second event now uses a shuffled 12-category bank of local positional sound effects. Each exposure has independent timing, direction, distance, pitch and gain; no adjacent duplicate category. At most two incidental effects are retained simultaneously. Continuous tension layers, heartbeat, music/world attenuation, 39.5s hush and final impact remain unchanged. All incidental effects stop on light recovery, disconnect or hush. They are presentation, not physical mobs or events.

## Asset contract
Current sounds.json maps twelve was-that-you:darkness.scatter.* IDs to vanilla sound events. The bank is ready for original sound effects, but no original OGG recordings have been included yet.

Create original nonverbal sound designs with recorded household foley or synthesized noise/tones; no player voice or private recording. Keep the game effects distinct from THE VOICE. Export mono Ogg Vorbis, 44.1 or 48 kHz, approximately 0.3–2 seconds for details; remove DC, fade clip edges, normalize perceptual loudness across the bank, retain headroom. Avoid piercing tones, clipping and abrupt volume spikes. Include 2–4 variations per category if possible.

Suggested bank:
- footstep: isolated soft impact on gravel or stone
- wood: low wooden tap
- chain: muffled metallic click
- stone: scattered pebble
- cave: diffuse spatial tail
- creak: short strained wood
- click: dry irregular tick
- rustle: dry leaves/fabric
- hollow: distant hollow resonance
- scrape: brief textured rub
- distant: low ambiguous rumble
- crack: muted transient

Put original OGGs in src/main/resources/assets/was-that-you/sounds/darkness/scatter/. Keep event IDs unchanged; replace each sounds.json event alias with file references, e.g. "was-that-you:darkness/scatter/footstep_01", "was-that-you:darkness/scatter/footstep_02". File references omit the extension. Keep vanilla fallback until files actually exist. Original heartbeat, two seamless texture loops and impact should be separate later, after listening tests.

## Validation
Use a disposable world and compare repeated exposures. Confirm no repeated adjacent category, no queued burst after lag, directional sound, clean stops and intact voice. Check that visual/accessibility and audio controls are honored. The new rule test checks 1000 seeds; full compile and subjective listening are still required.
