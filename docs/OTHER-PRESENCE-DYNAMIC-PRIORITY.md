# Dynamic Priority System (DPS)

See the [solo training overhaul and validation report](OTHER-PRESENCE-COGNITIVE-OVERHAUL.md) for the current decision flow, executor checks, local model and test coverage.

The solo training body's free-goal selector uses recomputed, inspectable
scores instead of a lottery or a succession of mutually overriding choices.
Inputs include inventory reserves, available recipes/stations, visible drops,
food opportunity and hunger, cave discovery, visible iron, house work,
strategic iron prerequisites, temperament, waiting time and recent outcomes.
An unoffered goal cannot be enabled by a score bonus. The existing iron
dependency resolver offers a high-priority executable preparation task;
cave/ore evidence boosts mining only once its expedition prerequisites are
met. No hidden ore detection. Scores are rebuilt, so repeated observation
does not accumulate unlimited bonuses. Feasible waiting adds at most 18;
recent success temporarily lowers priority and failures temporarily lower
the same tactic, while brain retry timers remain in effect. A discretionary
goal may be reconsidered every 40 ticks, after 50 ticks commitment, by a
25-point margin and 80-tick switch cooldown. Voluntary switches are not
counted as failed or successful tasks. Actual mining, smelting, combat,
terrain traversal, mine returns and manual instructions retain their own
physical execution and emergency rules. DPS currently applies only to
solo training, not the horror manifestation. /wtypresence status reports
winner, top four scores, contributing evidence and last voluntary switch.
Weights are initial tuning values; JUnit coverage added, full compile and
Minecraft validation pending.
