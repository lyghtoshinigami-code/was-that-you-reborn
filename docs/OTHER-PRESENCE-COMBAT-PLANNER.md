# Combat intelligence V2
Training-only state machine: weapon choice, approach, cooldown, critical
jump/fall, guard, reposition, retreat, confirmed hit and outcome memory.
Vanilla weapon profiles estimate damage, speed and remaining durability. Real
inventory swaps and the normal Mob attack pipeline remain authoritative.
A critical uses a real jump and a transient 50% attack damage multiplier only
during falling; it does not stack with sweep. Sword sweep damages only nearby
hostile mobs actively targeting the training body. Shield is equipped in the
offhand and actively used for a bounded interval; torch restored afterwards
when the original slot is intact. Ranged enemies may prompt path-based cover
search, and crowd pressure changes weapon and retreat preference.
Combat outcomes are recorded by mob type and weapon. This first version logs
experience but does not yet fit adaptive tactics from it. PvP provocation and
guided spar retain their prior bounded responses. Existing creeper retreat
logic remains. No ranged weapons, enchanting, exact player damage formula,
universal combat strategy, or validated shield durability behavior. Compile
and gameplay validation pending.
