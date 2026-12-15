# Worksite focus V8
The old WORK boundary called portable.beforeDeparture before dispatch. The table branch treated ordinary WOOD, MINE, EXPLORE, FOOD, HUNT, STORE and BUILD as departure, physically breaking the station and invalidating its memory before the next recipe. User reported infinite table placement and breaking.

- Automatic packing disabled during free autonomous progression. Worksites are retained; old in-flight recovery is settled without new breaking. Remembered stations can still be reused; a new station can be crafted normally if outside the known-station range or inaccessible. Explicit destination-based packing is deferred.
- Prepare recipe ingredients before bench placement; reserve four extra planks when making a new table. Existing station satisfies placement idempotently. Missing bench at execution is an explicit failure.
- Active wood work no longer interrupted by passive priority review. Executable recipes beat passive distractions unless hunger or injury takes precedence.
- Preserve V7 visual budget and horizon, reach, inventory, ownership and physical executors.

This is an integrated repair of the station/recipe/priority boundary, not a complete rewrite of the humanoid. Full Gradle and live testing pending. Regression source added.
