# Smart NPC baseline laboratory

Engine: Smart NPC 2.0.8, Fabric 1.21.1, Modrinth version vcWXOzhc, GPL-3.0-only.
https://modrinth.com/mod/smart-npc/version/vcWXOzhc
https://github.com/PlaIsMe/SmartNpc/tree/1.21.1

Run from repository root:
    .\gradlew -p autonomy-lab -Pengine=smartnpc runClient

Separate instance autonomy-lab/run-smartnpc. MineAgent and AI Pal remain available and unchanged; no WTY cognitive controller or mixins are loaded with Smart NPC. Architectury API 13.0.11 (Pzc2FP5K) and Forge Config API Port (N5qzq0XV, the version pinned in upstream Fabric build) are explicit runtime dependencies, because the first development launch reported both missing. Upstream chat LLM is opt-in, not required for this baseline. First-run configuration disables natural spawning and legacy chat, limits routine work to one NPC and disables remote force ticking. Existing lab configuration is preserved. Stay within simulation distance.

Create a fresh world, cheats enabled, preferably forest/plains beside exposed stone. Run:
    /summon smart_npc:player_npc ~2 ~ ~
    /give @s smart_npc:player_npc_inspector
Right-click the NPC with the inspector; X shows construction requirements, Alt toggles inspection camera and Z toggles trace logging while inspecting. These controls and entity/item IDs are verified from the upstream 1.21.1 source and translations.
Observe for 10–15 minutes in survival without granting the NPC equipment or changing its tasks. Record actual block removal, items in inventory, crafting/equipment changes, navigation, idle time, housing and whether it depends on human progression. Test second seed and reload if promising. The NPC may receive initial equipment or progress-based items through upstream rules: this baseline is not proof of independent vanilla progression or no X-ray. Do not incorporate GPL code until license and architecture review. No build or gameplay test executed here.
