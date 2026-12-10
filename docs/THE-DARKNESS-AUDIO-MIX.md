# Presence mix revision
The world attenuation mixin excludes MASTER and VOICE; the darkness effects are already MASTER-category local sounds. The prior spatial cues had low source gain and 3–8 block distances, so distance attenuation and overlapping layers were plausible causes of poor audibility, not proven runtime measurements.
- Incidental sounds: gain 0.23–0.41, distance 2.5–6 blocks.
- Heavy footsteps: gain 0.46–0.56, distance 2–3.5 blocks, floor height.
- Breaths and growls: gain 0.43–0.55, distance 1.4–2.4 blocks.
- Final presence: gain 0.57, distance 1.4–1.9 blocks.
- Priority cues temporarily lower the two tension loops and newly triggered heartbeat gains, then restore their normal curves. Master slider remains authoritative; no global volume boost. World fade, voice exclusion, 40-second timing, final hush, and accessibility options unchanged.
- Regression assertions cover source gain and distance bounds. Actual perceptual loudness still depends on sound asset, OpenAL attenuation, master setting and listening tests.
