# REBORN — FRAGILE LIGHT & ADVANCEMENTS

Base: foundation-the-darkness b13b61283e9bb7ac5887b8ab342f3a4faca4753a. THE VOICE, darkness timer, audio and visual systems unchanged apart from server advancement hooks.

## Weather
Only normal floor and wall torches in ticking Overworld chunks are indexed (palette-filtered on load, incremental block changes, no forced chunk loads). Actual rain at the torch decreases block light 14→9→4→0 at 15-second intervals. Sheltered/clear-weather partially damp torches recover one stage per 15 seconds. Extinguished torches stay extinguished; break/re-place to recover the vanilla torch. Wall orientation and vanilla drop are preserved. No normal lifetime. Lanterns and soul/redstone torches untouched. Wet stage persisted in block registry state; partial 15-second counter resets on unload/restart. Models use vanilla torch and unlit redstone torch models; verify cutout rendering and lighting in game.

## Moisture
Player inventory (including offhand) and dropped coal/charcoal are sampled once per second. Water/rain transforms the stack to a distinct wet item, with count and component patch preserved. No wet item recipes/fuel are registered. Dry after 60 sheltered seconds, or 10 seconds near in-game lit heat blocks; wet exposure resets progress. Dry progress lives in item custom data, survives saves. No chest/hopper/crafting-grid processing in this phase. Wet items in storage pause. Vanilla recipe uses dry coal/charcoal only. No change to ordinary dry fuel.

## Advancements
Native individual advancement files: root tick, vanilla torch recipe crafted, actual exposure reaching the first audible cue (30 ticks), late block-light repulsion, confirmed DARKNESS death, surviving an observed night into dawn (sleep accepted; leave/die resets attempt), witnessed nearby torch extinguishing, and drying wet coal in inventory or dropped nearby/owned. Weather attribution is a nearby witness (16 blocks), not permanent torch ownership. No item/XP rewards. Important events hidden until earned; English titles, localized short descriptions. Existing worlds receive the root when first played with this update. Native advancement persistence; current night attempt is session-local. No fabricated historical events.

## Future entity direction (not implemented)
Instinct: no interference. Understanding: observe lighting choices. Experimentation: rare isolated temporary extinction. Sabotage: purposeful isolated torch removal, later physical animation. Do not erode all preparations; avoid sabotage spam and preserve routes and alternatives. No physical entity or advanced AI added here.

## Validation
Pure rule tests included. Full Fabric compile, chunk lifecycle, models, save/reload, multiplayer attribution, recipe book, and each advancement must be verified in Minecraft. The 40-second timer and audio remain unchanged.
