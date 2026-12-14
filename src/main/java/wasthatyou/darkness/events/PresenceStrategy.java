package wasthatyou.darkness.events;

/** Long-term intentions, independent of the short-lived action executor. */
final class PresenceStrategy {
    enum Objective { STONE_TOOLS, IRON_TOOLS, IRON_ARMOR, MAINTAIN }
    record Stock(int pick,int sword,int axe,int armorCost,int iron,int rawIron,int stone,int logs,int planks,int sticks,int torches){}
    static Objective objective(Stock s){
        if(s.pick()<2)return Objective.STONE_TOOLS;
        if(s.pick()<3||s.sword()<3||s.axe()<3)return Objective.IRON_TOOLS;
        if(s.armorCost()>0)return Objective.IRON_ARMOR;
        return Objective.MAINTAIN;
    }
    static int ironRequired(Objective o,Stock s){
        return switch(o){
            case IRON_TOOLS -> (s.pick()<3?3:0)+(s.sword()<3?2:0)+(s.axe()<3?3:0);
            case IRON_ARMOR -> s.armorCost();
            default -> 0;
        };
    }
    static int missingIron(Objective o,Stock s){return Math.max(0,ironRequired(o,s)-s.iron()-s.rawIron());}
    // Vanilla Overworld distribution: generic guidance only; no ore coordinates.
    static double ironAltitudeScore(int y){
        return Math.max(0,12-Math.abs(y-16)*.16)+Math.max(0,12-Math.abs(y-232)*.13);
    }
    static PresencePlayerBrain.Goal next(Objective o,Stock s){
        var G=PresencePlayerBrain.Goal.NONE;
        if(o==Objective.MAINTAIN)return G;
        if(o==Objective.STONE_TOOLS){
            if(s.pick()==0)return G;
            if(s.sticks()<2)return s.planks()>=2||s.logs()>0?PresencePlayerBrain.Goal.CRAFT:PresencePlayerBrain.Goal.WOOD;
            return s.stone()<3?PresencePlayerBrain.Goal.MINE:PresencePlayerBrain.Goal.CRAFT;
        }
        int required=ironRequired(o,s);
        if(required<=0)return G;
        int nextCost=o==Objective.IRON_TOOLS?(s.pick()<3?3:s.sword()<3?2:3):Math.min(8,s.armorCost());
        if(s.iron()>=nextCost){
            if(o==Objective.IRON_TOOLS&&s.sticks()<2)return s.planks()>=2||s.logs()>0?PresencePlayerBrain.Goal.CRAFT:PresencePlayerBrain.Goal.WOOD;
            return PresencePlayerBrain.Goal.CRAFT;
        }
        if(s.rawIron()>0)return G; // existing furnace dependency planner handles it
        if(s.logs()<2&&s.planks()<4)return PresencePlayerBrain.Goal.WOOD;
        if(s.stone()<8)return PresencePlayerBrain.Goal.MINE;
        return PresencePlayerBrain.Goal.MINE;
    }
}
