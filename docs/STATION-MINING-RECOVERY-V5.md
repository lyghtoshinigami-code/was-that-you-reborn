# Station and mining recovery v5
Log from 20:52 to 21:27, policy iron-recovery-v3. 68 successful furnace placement receipts, 72 completed exploration receipts, 40 failed mining goals, six successful smelting receipts, no iron acquisition. Lines 3487–3507 prove a place/recover loop while food requires fuel. The longest logged staircase depth was eight.
- Require useful input and fuel before generic furnace placement. Gather fuel first; keep the furnace while raw food remains and hunger calls for cooking. Explicit iron dependency placement remains available.
- A blocked fuel-gathering objective can explore for timber instead of competing with itself.
- Staircase failures record specific causes; try other supported, visible directions before abandoning the expedition. Preserve floor and route restrictions. Allow up to 40 ore descent steps and a longer mining deadline, eight torches before non-exposed expeditions.
- Retain native movement and resource consumption. No injected items or hidden ore detection.
- This is a targeted repair, not proof of world progression. Full Gradle and runtime tests pending.
