package wasthatyou.darkness.events;

/** Inventory-derived progression. No world coordinates or side effects. */
final class PresenceProgression {
    enum Stage { WOOD_PICK, STONE_PICK, IRON_PICK, IRON_SWORD, IRON_AXE, IRON_CHEST, IRON_LEGS, IRON_HELMET, IRON_BOOTS, TORCHES, DIAMOND_PICK, COMPLETE }
    record Stock(int pick,int sword,int axe,boolean chest,boolean legs,boolean helmet,boolean boots,int torches){}
    static Stage next(Stock s){
        if(s.pick()==0)return Stage.WOOD_PICK;
        if(s.pick()<2)return Stage.STONE_PICK;
        if(s.pick()<3)return Stage.IRON_PICK;
        if(s.sword()<3)return Stage.IRON_SWORD;
        if(s.axe()<3)return Stage.IRON_AXE;
        if(!s.chest())return Stage.IRON_CHEST;
        if(!s.legs())return Stage.IRON_LEGS;
        if(!s.helmet())return Stage.IRON_HELMET;
        if(!s.boots())return Stage.IRON_BOOTS;
        if(s.pick()<4){if(s.torches()<4)return Stage.TORCHES;return Stage.DIAMOND_PICK;}
        return Stage.COMPLETE;
    }
    static boolean essential(Stage s){return s==Stage.WOOD_PICK||s==Stage.STONE_PICK||s==Stage.IRON_PICK;}
    static boolean canInterrupt(Stage s,String goal){
        if(s==Stage.COMPLETE)return false;
        return switch(goal){case "NONE","EXPLORE","REST","OBSERVE_MOB" -> true;case "WOOD" -> essential(s);default -> false;};
    }
}
