# Pursuer V10 post-grab playtest

The 36 existing IDs are preserved. The supplemental gzip adds 11 unique tracks from the supplied model, including the four POST_GRAB scenes. Verify 47/47 with /wtydark ai animations. The supplemental pack and CSV are shipped in the repository. Rebuild resources before testing.

In survival with operator permissions, use /wtydark stop then /wtydark spawn. Stand nearby on an unobstructed dry floor in darkness. Use /wtydark ai face_to_face, /wtydark ai grab_roar, /wtydark ai blackout_stare or /wtydark ai silent_release. The command requires a valid close target and bypasses random selection. /wtydark ai status displays the active clip and server tick. Animation previews alone do not capture a player.

Normal V10 pursuit rolls a one-in-three grab at a confirmed swipe contact instead of dealing swipe damage, with a ten-second cooldown after the scene. Recent running favors roar, darkness favors stare and other approaches favor curiosity. Selection excludes the previous primary scene. Release may start directly. Time in ticks is 62/44/65 followed by 55 for release. The roar peak is tick 15. The fingers open early in the supplied release clip. Detachment remains at tick 32 before arm withdrawal.

The CSV samples the four right finger bases, head with muzzle offset, and both hoof pivots at 20 Hz. Validate the grip visually against the installed geometry. Check the victim and a second observer, Shift dismount, disconnect, blocked grip path, a low ceiling, creature removal and return of ambient audio. The pressure cue uses a vanilla gust and the low-frequency echo uses layered existing sounds. Client accessibility settings in config/wty-darkness-client.properties are terrorTremor=false, visualMode=reduced or off, and terrorSounds=false. No world lighting changes.

The Java state tests and asset checks are independent of Minecraft. Fabric compilation, in-game alignment, shader compatibility and multiplayer behavior require a game playtest.
