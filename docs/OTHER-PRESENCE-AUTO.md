# Automatic autonomous experiment

Enable once in each world with `/wtypresence auto on` (or `/wtypresence auto`).
Requires the same operator permission as the existing wtypresence commands.

The saved world memory stores the owner UUID. The training humanoid is created in
independent mode without requiring a house or companion command. If the world is
reopened, the server checks for the owner's presence every 100 ticks and attempts
a safe spawn near the player only if the single manifestation slot is free.
An active body is reused; normal humanoid scheduling is suspended while auto mode
is enabled. A Pursuer or blackout already in progress is not forcefully replaced
by automatic spawning.

Disable with `/wtypresence auto off`; this saves the preference and removes the
owner's training body after flushing carried items. Legacy companion off disables
the saved automatic mode as well. Legacy solo off disables auto but leaves the
training body active.

The body itself is still not serialized across world restart. Inventory, residence
and learned skills are restored through existing shared memory; exact position,
current task and physical entity identity are not restored. A new spawn requires
a loaded suitable ground position. No offline simulation while server is stopped.

Validation: compile and in-game reload / spectator / duplicate-body / off tests
still required.
