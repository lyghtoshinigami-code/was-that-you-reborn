# Progression and water stabilization
Changes on the cognitive overhaul branch: exposed reachable iron can be mined
before preparing dark-expedition lighting; open-sky surface awareness does not
consume a trail of torches at night; underground visibility stays constrained.
Generic charcoal/smelting offers no longer compete with unrelated progression
dependencies. Charcoal uses wood-based fuel rather than consuming the coal
needed for the next torch. A bounded house milestone can win priority once
per 600 ticks when actual materials and a site exist. Ordinary iron/coal
blocks can be excavated during supported terrain work, subject to existing
tool, permission and protected-floor checks. Water movement exits the land
jump state and a separately arbitrated shore recovery uses vanilla buoyancy,
navigation and movement inputs. No underwater mining, diving planner,
infinite air or long-distance ocean routes.
Regression test added for exposed ore. No game run, build or test execution
performed for this patch; numerical thresholds are initial policy choices.

Hunger now drains by activity rather than a fixed 400-tick timer. Critical
hunger with no food opportunity triggers surface/grass-biased scouting.
The miner attempts native torch crafting before abandoning a lit return trail.
Visible ore selection prefers the closest candidate.
