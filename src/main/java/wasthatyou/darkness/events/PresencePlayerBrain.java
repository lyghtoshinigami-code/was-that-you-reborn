package wasthatyou.darkness.events;

import java.util.EnumMap;

/** Bounded needs-driven planner for the training humanoid, independent of player commands. */
final class PresencePlayerBrain {
    enum Goal { NONE, COLLECT, FOOD, WOOD, CRAFT, STATION, FURNACE, SMELT, MINE, EXPLORE }
    private final EnumMap<Goal,Integer> retry=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> failures=new EnumMap<>(Goal.class);
    private Goal goal=Goal.NONE;
    private int deadline,nextDecision;
    Goal goal(){return goal;}
    boolean ready(int tick){return tick>=nextDecision;}
    boolean expired(int tick){return goal!=Goal.NONE&&tick>=deadline;}
    boolean available(Goal g,int tick){return tick>=retry.getOrDefault(g,0);}
    Goal choose(int tick,int logs,int planks,int sticks,int stone,boolean pick,boolean table,boolean nearbyTable,boolean drop,boolean permitted,boolean food,boolean upgrade,boolean smelt,boolean furnace){
        if(permitted&&food&&available(Goal.FOOD,tick))return Goal.FOOD;
        if(permitted&&drop&&available(Goal.COLLECT,tick))return Goal.COLLECT;
        if(permitted&&smelt&&available(Goal.SMELT,tick))return Goal.SMELT;
        if(permitted&&furnace&&available(Goal.FURNACE,tick))return Goal.FURNACE;
        boolean canCraft=logs>0&&planks<12||planks>=2&&sticks<8||planks>=4&&!table&&!nearbyTable||nearbyTable&&(upgrade||sticks>=2&&(stone>=3||planks>=3));
        if((!pick||upgrade)&&canCraft&&available(Goal.CRAFT,tick))return Goal.CRAFT;
        if(permitted&&(!pick||upgrade)&&table&&!nearbyTable&&available(Goal.STATION,tick))return Goal.STATION;
        if(permitted&&pick&&available(Goal.MINE,tick))return Goal.MINE;
        if(permitted&&logs<5&&planks<16&&available(Goal.WOOD,tick))return Goal.WOOD;
        if(canCraft&&available(Goal.CRAFT,tick))return Goal.CRAFT;
        return Goal.EXPLORE;
    }
    void start(Goal next,int tick){goal=next;deadline=tick+(next==Goal.EXPLORE?260:next==Goal.COLLECT?180:next==Goal.SMELT?500:440);}
    void finish(int tick,boolean success){
        if(goal!=Goal.NONE){
            int streak=success?0:Math.min(5,failures.getOrDefault(goal,0)+1);
            failures.put(goal,streak);retry.put(goal,tick+(success?30:80*streak));
        }
        goal=Goal.NONE;nextDecision=tick+(success?12:20);
    }
    void interrupt(){goal=Goal.NONE;}
    String status(int tick){return goal+" deadline="+Math.max(0,deadline-tick)+" failures="+failures;}
}
