# Other Presence — progression and survival audit
## Root causes found in source
* Smelting accepted one item at a time and rejected furnaces with leftover fuel.
* A lost or interrupted furnace interaction could strand real items in the world.
* Iron upgrades competed with random leisure tasks; the nighttime home routine
  could stop cooking and crafting.
* Existing tools were scored by tier alone, even when about to break.
* Food selection ignored nutrition and could select raw or harmful food.
* A failed path to a remembered workbench could be attempted repeatedly.
## Changes
* Batch up to eight inputs with coal, real furnace block entity transactions,
  replenishment of fuel and collection of output during processing.
* Persist the latest registered furnace/workbench coordinates. Protect them from
  self-mining. Recover accessible owned furnace contents after interruption.
* Prioritize iron pickaxes, swords and axes, then shields and iron armor;
  keep wooden and stone tools rather than delete them. Prefer durable equal tools.
* Allow useful production at night at a lit home, prioritize cooking when hungry.
* Choose better food; reserve raw food for emergency use. Preserve prior mining
  breadcrumb routes if the home routine interrupts mining.
* Failed table routes have a bounded cooldown. Batch jobs have a bounded deadline.
## Validation
* Pure policy tests added for batch sizes, tool wear, and food urgency.
* In-game gate: give 12 raw iron, 5 coal, 4 logs, 12 planks, 3 sticks,
  a stone pickaxe, furnace and crafting table; observe placing the stations,
  collecting iron, crafting upgraded equipment, and consuming real materials.
* Interrupt a running furnace job, then verify the body returns to collect it.
* Check hunger with raw food, inaccessible workstations, and mine exit during home return.
## Known limits
This is still an entity emulating a survival player, not a ServerPlayer.
Not all recipes, brewing, enchantment, beds, dimensions, trading, farming,
shield blocking or player UI are implemented. Station memory tracks the latest
station of each type per world/dimension, not a full ownership database.
Full integrated compilation and game validation remain required.
