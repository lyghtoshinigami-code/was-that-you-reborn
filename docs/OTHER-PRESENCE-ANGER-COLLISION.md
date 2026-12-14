# Collision and provocation
Training humanoid ignores entity pushing, rather than changing its block collision
or making it invulnerable. This deliberately approximates traversal, not exact
vanilla player physics. Normal horror manifestations retain ordinary pushing.
Three accepted player damage events from the same attacker within consecutive
160-tick windows allow a short defensive response; creative and spectator players
and servers with PvP disabled are excluded. A successful response ends it.
Three repeated watchdog observations of an animal in the blocked path can trigger
one nearby response; merely following the humanoid is not provocation. Anger
decays and is target-specific. Health emergencies retain priority. If weak it
retreats instead of fighting. Work resumes from the existing persistent strategy.
Mine exit now tracks improvement toward its waypoint rather than motion alone;
a stale exit trail may be dropped after repeated failures if safely above ground.
No changes to actual block collision or normal horror mode. Integrated build and
playtest required.
