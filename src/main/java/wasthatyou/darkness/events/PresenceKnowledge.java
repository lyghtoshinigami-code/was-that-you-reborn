package wasthatyou.darkness.events;

import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;

/**
 * The training body's executable vocabulary. Cost is a planning estimate in ticks,
 * never a replacement for the world recipe, reach, mining speed or furnace clock.
 * There are no model-supplied block coordinates, item identifiers or quantities.
 */
enum PresenceKnowledge {
    LOG(Goal.WOOD, 100, "visible natural timber", "logs acquired"),
    BOARDS(Goal.CRAFT, 12, "one convertible log", "planks in inventory"),
    STICKS(Goal.CRAFT, 12, "two planks", "sticks in inventory"),
    TABLE(Goal.CRAFT, 12, "four planks", "crafting table in inventory"),
    SET_TABLE(Goal.STATION, 24, "carried table, supported face", "table placed"),
    WOOD_PICK(Goal.CRAFT, 24, "table, three planks, two sticks", "usable pickaxe"),
    STONE(Goal.MINE, 120, "usable pickaxe, accessible rock", "furnace stone acquired"),
    STONE_PICK(Goal.CRAFT, 24, "table, three cobbles, two sticks", "stone pickaxe"),
    KILN(Goal.CRAFT, 24, "table, eight cobbles", "furnace in inventory"),
    SET_KILN(Goal.FURNACE, 24, "carried furnace, supported face", "furnace placed"),
    CHARCOAL(Goal.SMELT, 200, "furnace, burnable log, separate fuel", "charcoal collected"),
    TORCH(Goal.CRAFT, 12, "coal or charcoal, one stick", "torches in inventory"),
    ORE(Goal.MINE, 400, "stone pick or better, illumination", "raw iron acquired"),
    REFINE(Goal.SMELT, 200, "furnace, raw iron, fuel", "ingots collected"),
    TEND(Goal.SMELT, 200, "own active furnace or output", "output collected"),
    IRON_PICK(Goal.CRAFT, 24, "table, three ingots, two sticks", "iron pickaxe"),
    IRON_SWORD(Goal.CRAFT, 24, "table, two ingots, one stick", "iron sword"),
    IRON_AXE(Goal.CRAFT, 24, "table, three ingots, two sticks", "iron axe"),
    ARMOR(Goal.CRAFT, 24, "table, ingots for missing slot", "armor piece acquired"),
    SEEDS(Goal.FOOD, 60, "visible grass, free inventory", "grass broken and seed drops checked"),
    SOW(Goal.FOOD, 80, "hoe, seed, reachable soil near water", "wheat planted"),
    STONE_HOE(Goal.CRAFT, 24, "table, two cobbles, two sticks", "hoe acquired"),
    BREAD(Goal.CRAFT, 24, "table, three wheat", "bread acquired"),
    DIAMOND(Goal.MINE, 480, "iron pick, light, observed ore or survey", "diamond acquired"),
    DIAMOND_PICK(Goal.CRAFT, 24, "table, three diamonds, two sticks", "diamond pickaxe"),
    DIAMOND_SWORD(Goal.CRAFT, 24, "table, two diamonds, one stick", "diamond sword"),
    DIAMOND_AXE(Goal.CRAFT, 24, "table, three diamonds, two sticks", "diamond axe"),
    SCOUT(Goal.EXPLORE, 160, "reachable unexplored region", "arrived at waypoint"),
    HARVEST(Goal.FOOD, 60, "visible mature crop, replanting seed", "crop harvested and replanted"),
    STORE(Goal.STORE, 40, "surplus and own storage", "items moved or chest placed"),
    SHELTER(Goal.BUILD, 100, "validated project and materials", "verified project step"),
    PICKUP(Goal.COLLECT, 40, "visible drop, free capacity", "items transferred"),
    WATCH(Goal.OBSERVE_MOB, 60, "visible living mob", "observation completed"),
    OTHER(Goal.NONE, 0, "native only", "executor receipt"),
    COAL(Goal.MINE, 120, "visible coal ore, usable pickaxe", "coal physically acquired");

    final Goal goal;
    final int ticks;
    final String requires, success;
    PresenceKnowledge(Goal goal, int ticks, String requires, String success) {
        this.goal=goal; this.ticks=ticks; this.requires=requires; this.success=success;
    }
    String limit(){
        return switch(goal){
            case MINE,WOOD -> "visible block within four blocks, mobGriefing";
            case CRAFT -> bench()?"one 3x3 recipe at table":"one 2x2 recipe";
            case SMELT -> "real fuel, furnace clock, own output";
            case STATION,FURNACE,BUILD -> "reachable face, real materials, mobGriefing";
            case FOOD -> "visible crop, grass or supported irrigated soil; actual tools and seeds";
            case COLLECT -> "free capacity and physical pickup";
            case EXPLORE,OBSERVE_MOB -> "local navigable area";
            case STORE -> "surplus only";
            default -> "not callable";
        };
    }
    String failure(){
        return switch(goal){
            case MINE,WOOD -> "occlusion, unsafe floor, tool or drop lost";
            case CRAFT -> "recipe mismatch, missing input or no space";
            case SMELT -> "fuel exhausted, station lost or no capacity";
            case STATION,FURNACE,BUILD -> "collision, no support or denied";
            case FOOD -> "crop changed or no seed";
            case STORE,COLLECT -> "unreachable or full";
            case EXPLORE,OBSERVE_MOB -> "route or target lost";
            default -> "unavailable";
        };
    }
    boolean bench() {
        return switch(this) {
            case WOOD_PICK, STONE_PICK, KILN, IRON_PICK, IRON_SWORD, IRON_AXE, ARMOR, STONE_HOE, BREAD, DIAMOND_PICK, DIAMOND_SWORD, DIAMOND_AXE -> true;
            default -> false;
        };
    }
    static PresenceKnowledge ordinary(Goal goal) {
        return switch(goal) {
            case EXPLORE -> SCOUT;
            case WOOD -> LOG;
            case FOOD -> HARVEST;
            case BUILD -> SHELTER;
            case STORE -> STORE;
            case COLLECT -> PICKUP;
            case OBSERVE_MOB -> WATCH;
            default -> OTHER;
        };
    }
    static int nextIronCost(PresenceStrategy.Stock stock, int armorCost) {
        return stock.pick()<3 ? 3 : stock.sword()<3 ? 2 : stock.axe()<3 ? 3 : armorCost;
    }
}
