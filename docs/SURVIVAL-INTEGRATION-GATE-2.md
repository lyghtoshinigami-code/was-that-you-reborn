# Survival integration gate 2

Design: the player-like objective is a real inventory/world milestone, not a movement animation. A dependency can yield to safety or a useful alternative, but not to arbitrary exploration. Based on vanilla early survival: wood, stone, light/fuel, iron, food and shelter, then further progression. See https://minecraft.wiki/w/Tutorial:Beginner%27s_guide.

- Mandatory stone/iron pickaxe dependencies take precedence over side projects until the iron pick is available; blocked tasks may yield to other projects.
- Exploration is offered for missing resources, a worksite or an explicit survey; generic exploration no longer has an unconditional score. Cooldowns can use useful reserve work or short rest.
- Workstations consider a bounded set of nearby reachable ground positions, and relocate when no placement can be found. Physical aim, collision, reach and actual inventory consumption remain required.
- Farm search considers grass and water and does not keep initiating new planting while the local plot cap is reached.
- Vanilla armor layer uses the actual synchronized equipment slots, including inner and outer armor geometry.
- Rare optional sprint-hop omissions and occasional attention gestures are cosmetic and bounded. They do not alter required navigation jumps or grant damage. Accidental item drops and physical attention hits are not included in this gate.

Verification pending: Gradle compile/test/build and in-world tests for station recovery on uneven terrain, first iron, prolonged survival, house, farm, diamonds, armor rendering and interactions. No claim of full integration or verified player parity.
