# Other Presence — survival knowledge

This update adds explicit vanilla recipe dependencies to the autonomous planner,
not an unrestricted general Minecraft player. All crafted and smelted products
are validated with the actual recipe manager. Furnace processing uses the real
block entity and consumes ingredients and fuel.

- Light preparation: gather wood, obtain stone, craft/place a furnace, smelt
  charcoal with wooden fuel if needed, and craft torches; keep a small light reserve.
- Smelt ordinary ores and cook raw food using valid furnace recipes.
- Basic additional crafts: shovel, iron axe, shield, bread, chest.
  Shield crafting does not imply active shield blocking.
- Harvest mature carrots, potatoes, wheat, and beetroot; replant using real drops.
- Storage near the completed home: craft/place a registered chest, deposit surplus
  terrain blocks and wood after the house is complete, keep old tools as backup.
  Do not delete excess items or use arbitrary player chests in independent mode.
- House selection scores reachable clear sites, nearby space, water, wood, and sky
  exposure. Existing house plans are retained.
- Do not collect unlimited dirt. Existing carried dirt is retained.
- In darkness, craft torches from known carried materials if possible. Otherwise
  retain the existing retreat-to-light behavior; furnace operation still requires
  a reachable furnace and physical ingredients.

Limitations: no full vanilla recipe graph, arbitrary structures, beds/sleep,
new farmland establishment, shield combat, or unrestricted inventory planning.
Storage only operates near home, and existing stored supplies are not yet
automatically retrieved. Compilation and in-game regression remain pending.
