package wasthatyou.darkness.events;

/** Explicit prerequisites, rather than random free-goal selection. */
final class PresenceIronPlan {
    enum Task { NONE, WOOD, CRAFT, STATION, FURNACE, SMELT, STONE, IRON, SEARCH }
    record Supply(int logs,int planks,int sticks,int stone,int torches,int coal,
                  int rawIron,int iron,int nextCost,boolean toolCraft,
                  boolean tableKnown,boolean tableCarried,boolean furnaceKnown,
                  boolean furnaceCarried,boolean furnaceOutput,boolean furnaceInput,
                  boolean furnaceReady,boolean search) {}
    static Task table(Supply s){
        if(s.tableKnown())return Task.CRAFT;
        if(s.tableCarried())return Task.STATION;
        return s.logs()>0||s.planks()>=4?Task.CRAFT:Task.WOOD;
    }
    static Task furnace(Supply s){
        if(s.furnaceKnown())return Task.SMELT;
        if(s.furnaceCarried())return Task.FURNACE;
        if(s.stone()<8)return Task.STONE;
        return table(s);
    }
    static Task choose(Supply s){
        if(s.furnaceOutput()||s.furnaceInput()&&s.furnaceReady())return Task.SMELT;
        if(s.iron()>=s.nextCost()){
            if(s.toolCraft()&&s.sticks()<2)return s.planks()>=2||s.logs()>0?Task.CRAFT:Task.WOOD;
            return table(s);
        }
        if(s.rawIron()>0||s.furnaceInput()){
            if(s.coal()==0&&s.planks()==0&&s.logs()==0&&!s.furnaceReady())return Task.WOOD;
            return furnace(s);
        }
        if(s.torches()<4){
            if(s.coal()>0)return s.sticks()>0||s.planks()>=2||s.logs()>0?Task.CRAFT:Task.WOOD;
            if(s.logs()==0||s.logs()==1&&s.planks()==0)return Task.WOOD;
            return furnace(s);
        }
        return s.search()?Task.SEARCH:Task.IRON;
    }
}
