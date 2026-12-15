package wasthatyou.darkness.events;

import java.util.EnumMap;

/** Bounded needs-driven planner for the training humanoid, independent of player commands. */
final class PresencePlayerBrain {
    enum Goal { NONE, COLLECT, FOOD, WOOD, CRAFT, STATION, FURNACE, SMELT, MINE, BUILD, STORE, OBSERVE_MOB, HUNT, REST, EXPLORE }
    private final EnumMap<Goal,Integer> retry=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> failures=new EnumMap<>(Goal.class);
    private Goal goal=Goal.NONE;
    private int deadline,nextDecision,pausedAt=-1;
    private final PresenceControl control=new PresenceControl();
    PresenceControl control(){ return control; }
    boolean paused(){ return pausedAt>=0; }
    void suspend(int tick){ if(goal!=Goal.NONE && !paused()) pausedAt=tick; }
    int resume(int tick) {
        if(!paused()) return 0;
        int elapsed=Math.max(0,tick-pausedAt);
        deadline+=elapsed;pausedAt=-1;
        return elapsed;
    }
    Goal goal(){return goal;}
    boolean ready(int tick){return tick>=nextDecision;}
    boolean expired(int tick){return !paused()&&goal!=Goal.NONE&&tick>=deadline;}
    boolean available(Goal g,int tick){return tick>=retry.getOrDefault(g,0);}
    int failureCount(Goal g){return failures.getOrDefault(g,0);}
    Goal choose(int tick,int logs,int planks,int sticks,int stone,boolean pick,boolean table,boolean nearbyTable,boolean drop,boolean permitted,boolean food,boolean upgrade,boolean smelt,boolean furnace){
        if(permitted&&food&&available(Goal.FOOD,tick))return Goal.FOOD;
        if(permitted&&drop&&available(Goal.COLLECT,tick))return Goal.COLLECT;
        if(permitted&&smelt&&available(Goal.SMELT,tick))return Goal.SMELT;
        if(permitted&&furnace&&available(Goal.FURNACE,tick))return Goal.FURNACE;
        boolean canCraft=logs>0&&planks<12||planks>=2&&sticks<2||planks>=4&&!table&&!nearbyTable&&(!pick||upgrade)||nearbyTable&&(upgrade||!pick&&sticks>=2&&(stone>=3||planks>=3));
        if((!pick||upgrade)&&canCraft&&available(Goal.CRAFT,tick))return Goal.CRAFT;
        if(permitted&&(!pick||upgrade)&&table&&!nearbyTable&&available(Goal.STATION,tick))return Goal.STATION;
        if(permitted&&pick&&available(Goal.MINE,tick))return Goal.MINE;
        if(permitted&&logs<5&&planks<16&&available(Goal.WOOD,tick))return Goal.WOOD;
        if(canCraft&&available(Goal.CRAFT,tick))return Goal.CRAFT;
        return Goal.EXPLORE;
    }
    void start(Goal next,int tick){pausedAt=-1;goal=next;deadline=tick+(next==Goal.EXPLORE?520:next==Goal.COLLECT?180:next==Goal.SMELT?2400:next==Goal.MINE?3600:next==Goal.WOOD?1800:440);}
    void finish(int tick,boolean success){
        pausedAt=-1;
        if(goal!=Goal.NONE){
            int streak=success?0:Math.min(5,failures.getOrDefault(goal,0)+1);
            failures.put(goal,streak);retry.put(goal,tick+PresenceActionRules.retryDelay(success,streak));
        }
        // Do not launch a survey during the cooldown between two successful recipes.
        goal=Goal.NONE;nextDecision=tick+(success?PresenceActionRules.retryDelay(true,0):20);
    }
    void interrupt(){goal=Goal.NONE;pausedAt=-1;}
    String status(int tick){return goal+" owner="+control.owner()+" paused="+paused()+" deadline="+Math.max(0,deadline-(paused()?pausedAt:tick))+" failures="+failures;}
}
