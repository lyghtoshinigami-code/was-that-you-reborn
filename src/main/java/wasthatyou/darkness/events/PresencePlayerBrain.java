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
    // Basic Minecraft knowledge: obtain the prerequisites before spending time on leisure.
    static Goal foundation(int logs,int planks,int sticks,boolean pick,boolean table,boolean nearTable,boolean drop,boolean food,boolean permitted,java.util.function.Predicate<Goal> available){
        if(!permitted)return Goal.NONE;
        if(food&&available.test(Goal.FOOD))return Goal.FOOD;
        if(drop&&available.test(Goal.COLLECT))return Goal.COLLECT;
        if(pick)return Goal.NONE;
        if(logs>0&&planks<9&&available.test(Goal.CRAFT))return Goal.CRAFT;
        if(planks>=2&&sticks<2&&available.test(Goal.CRAFT))return Goal.CRAFT;
        if(nearTable&&planks>=3&&sticks>=2&&available.test(Goal.CRAFT))return Goal.CRAFT;
        if(table&&!nearTable&&available.test(Goal.STATION))return Goal.STATION;
        if(planks>=4&&!table&&!nearTable&&available.test(Goal.CRAFT))return Goal.CRAFT;
        if(available.test(Goal.WOOD))return Goal.WOOD;
        return Goal.EXPLORE;
    }
    private Goal previous=Goal.NONE;
    private int repetitions;
    // Soft preferences, not a fixed progression sequence. All choices remain physically feasible.
    Goal chooseFree(int tick,java.util.Random random,PresenceMemory memory,java.util.UUID subject,
                    int logs,int planks,int sticks,int stone,boolean pick,boolean table,boolean nearbyTable,
                    boolean drop,boolean permitted,boolean food,boolean upgrade,boolean smelt,boolean furnace,
                    boolean build,boolean store,boolean mob,boolean hunt,boolean hungry,PresenceTemperament temperament){
        Goal essential=foundation(logs,planks,sticks,pick,table,nearbyTable,drop,food&&hungry,permitted,g->available(g,tick));
        if(essential!=Goal.NONE)return essential;
        var weights=new EnumMap<Goal,Double>(Goal.class);
        weights.put(Goal.EXPLORE,2.2);
        weights.put(Goal.REST,.25);
        if(mob)weights.put(Goal.OBSERVE_MOB,1.8);
        if(permitted){
            if(drop)weights.put(Goal.COLLECT,3.0);
            if(food)weights.put(Goal.FOOD,hungry?12.0:3.0);
            if(smelt)weights.put(Goal.SMELT,6.0);
            if(furnace)weights.put(Goal.FURNACE,4.0);
            if(table&&!nearbyTable&&(!pick||upgrade))weights.put(Goal.STATION,pick?2.8:5.0);
            if(pick)weights.put(Goal.MINE,stone<12?5.0:2.5);
            weights.put(Goal.WOOD,logs<5&&planks<16?5.5:1.1);
            if(build)weights.put(Goal.BUILD,2.1);
            if(store)weights.put(Goal.STORE,2.5);
            if(hunt)weights.put(Goal.HUNT,hungry?3.2:1.2);
        }
        boolean canCraft=logs>0&&planks<12||planks>=2&&sticks<2||planks>=4&&!table&&!nearbyTable&&(!pick||upgrade)||nearbyTable&&(upgrade||!pick&&sticks>=2&&(stone>=3||planks>=3));
        if(canCraft)weights.put(Goal.CRAFT,upgrade||!pick?6.0:2.0);
        double total=0;
        for(var entry:weights.entrySet()){
            Goal g=entry.getKey();
            if(!available(g,tick)){entry.setValue(0.0);continue;}
            String key="player_goal_"+g.name().toLowerCase(java.util.Locale.ROOT);
            int success=memory.activityKnowledge(subject,key+"_success");
            int failed=memory.activityKnowledge(subject,key+"_failed");
            double experience=(success+3.0)/(success+failed+6.0);
            double variety=g==previous?1.0/(1+repetitions*.65):1.0;
            double weight=entry.getValue()*(.65+experience)*variety*temperament.weight(g);
            entry.setValue(weight);total+=weight;
        }
        if(total<=0)return Goal.EXPLORE;
        double draw=random.nextDouble()*total;
        for(var entry:weights.entrySet()){draw-=entry.getValue();if(draw<0)return entry.getKey();}
        return Goal.EXPLORE;
    }
    void start(Goal next,int tick){pausedAt=-1;if(previous==next)repetitions++;else{previous=next;repetitions=1;}goal=next;deadline=tick+(next==Goal.EXPLORE?520:next==Goal.COLLECT?180:next==Goal.SMELT?2400:next==Goal.MINE?3600:next==Goal.WOOD?1800:440);}
    void finish(int tick,boolean success){
        pausedAt=-1;
        if(goal!=Goal.NONE){
            int streak=success?0:Math.min(5,failures.getOrDefault(goal,0)+1);
            failures.put(goal,streak);retry.put(goal,tick+PresenceActionRules.retryDelay(success,streak));
        }
        goal=Goal.NONE;nextDecision=tick+(success?12:20);
    }
    void interrupt(){goal=Goal.NONE;pausedAt=-1;}
    String status(int tick){return goal+" owner="+control.owner()+" paused="+paused()+" deadline="+Math.max(0,deadline-(paused()?pausedAt:tick))+" failures="+failures;}
}
