# DARK TERROR — 40-second atmospheric balance
Current limit: 800 consecutive server ticks (40 seconds at 20 TPS). Earlier 60-second design is superseded.
- World sound and music fade from the first exposure tick to 1% at the threshold. Master and voice categories stay exempt.
- Heartbeat begins at 5 seconds, with a gradually shorter interval (30 to 9 ticks). Low hum starts at 6.5s; second detuned layer at 17.5s. Three variable cues before 30s and one at 31–36s.
- Final half-second: stop both loops, heartbeat and random cue; then the existing final impact. Message: A escuridão te consumiu.
- Fog, warning and tremor progression scaled to the new duration. No stronger flashing, sound peaks, or changes to actual player control. Existing accessibility settings preserved.
- Returning to light resets exposure. Server explicitly sends first, hush and fatal ticks. No changes to speech/voice files.
- Unit tests updated for the new timing; full Gradle and in-game audiovisual validation still required.
