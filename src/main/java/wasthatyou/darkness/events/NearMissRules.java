package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Shared cadence and recency for almost-encounters. No real hunt is ever selected here. */
final class NearMissRules {
    private NearMissRules(){}
    static final int SECOND=20, MINUTE=1200, MAX_CAMPS=8, MAX_ACTIONS=64;
    enum Kind {
        DOORWAY(3), TREE_PEEK(3), TUNNEL_CROSSING(3), NAME_TAG(4),
        RETREATING_STEPS(2), CLOSING_DOOR(3), STAIR_STEPS(3), DRIFTING_BOAT(3),
        MINING_STOPS(3), BUILDING_STOPS(3), FRESH_ITEM(2), FRESH_TREE(3),
        VOICE_REPLY(3), KNOCK_REPLY(3), MINING_REPLY(3), WARM_CAMP(3);
        final int day;
        Kind(int day){this.day=day;}
        boolean reactive(){return this==VOICE_REPLY||this==KNOCK_REPLY||this==MINING_REPLY;}
    }
    static int cooldown(IntUnaryOperator rng){return 12*MINUTE+rng.applyAsInt(33*MINUTE+1);}
    static int quietAfter(IntUnaryOperator rng){return 4*MINUTE+rng.applyAsInt(8*MINUTE+1);}
    static boolean fresh(long now,long action){return action>=0&&now>=action&&now-action<=60;}
    static boolean campReady(long now,long visitedAt,int stage){
        return stage<2&&visitedAt>=0&&now>=visitedAt&&now-visitedAt>=20*MINUTE;
    }
    static List<Kind> options(long day,boolean knock,boolean mine,boolean voice,Kind last,Kind earlier,IntUnaryOperator rng){
        return options(day,knock,mine,voice,last,earlier,k->1,rng);
    }
    static List<Kind> options(long day,boolean knock,boolean mine,boolean voice,Kind last,Kind earlier,java.util.function.ToIntFunction<Kind> weight,IntUnaryOperator rng){
        var pool=new ArrayList<Kind>();
        for(Kind k:Kind.values()){
            if(day<k.day||k==last||k==earlier)continue;
            if(k==Kind.KNOCK_REPLY&&!knock||k==Kind.MINING_REPLY&&!mine||k==Kind.VOICE_REPLY&&!voice)continue;
            pool.add(k);
        }
        // A recent action gives a rare scene context, never an independent automatic event.
        var result=new ArrayList<Kind>();
        var reactive=pool.stream().filter(Kind::reactive).toList();
        if(!reactive.isEmpty()&&rng.applyAsInt(100)<55){
            Kind k=reactive.get(DreadRefinementRules.weightedIndex(reactive,weight,rng));result.add(k);pool.remove(k);
        }
        while(!pool.isEmpty()&&result.size()<4)result.add(pool.remove(DreadRefinementRules.weightedIndex(pool,weight,rng)));
        return List.copyOf(result);
    }
    static int pulseGap(IntUnaryOperator rng){return 8+rng.applyAsInt(13);}
    static boolean stopAudio(double distanceSquared,boolean visible){return visible||distanceSquared<=4*4||distanceSquared>18*18;}
}
