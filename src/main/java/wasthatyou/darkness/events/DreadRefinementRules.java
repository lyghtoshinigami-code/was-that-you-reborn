package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

/** Bounded event-output memory. Measures what the mod emitted, not a person's mental state. */
public final class DreadRefinementRules {
    private DreadRefinementRules(){}
    static final int MINUTE=1200, HISTORY_WINDOW=120*MINUTE, MAX_MARKS=160;
    static final int THREAD_MIN=5*MINUTE, THREAD_MAX=60*MINUTE, THREAD_GAP=12*MINUTE, MAX_THREADS=12, MAX_THREAD_USES=2;
    enum Theme { WOOD, MINING, CAMP, TRAVEL }
    record Mark(String key,long tick){}
    static List<Mark> add(List<Mark> history,String key,long now){
        var out=new ArrayList<Mark>();
        for(Mark m:history)if(m.tick<=now&&now-m.tick<HISTORY_WINDOW)out.add(m);
        out.add(new Mark(key,now));
        if(out.size()>MAX_MARKS)out.subList(0,out.size()-MAX_MARKS).clear();
        return List.copyOf(out);
    }
    static int frequency(List<Mark> history,String key,long now){
        int result=0;
        for(Mark m:history)if(m.key.equals(key)&&m.tick<=now){
            long age=now-m.tick;
            if(age<30L*MINUTE)result+=3;else if(age<60L*MINUTE)result+=2;else if(age<HISTORY_WINDOW)result++;
        }
        return result;
    }
    static int weight(int base,int frequency){
        // Recent repetition lowers probability, but never permanently removes a valid event.
        return Math.max(1,(int)Math.round(base*3.0/(3+Math.max(0,frequency))));
    }
    static <T> int weightedIndex(List<T> pool,ToIntFunction<T> weight,IntUnaryOperator rng){
        int total=0;for(T item:pool)total+=Math.max(1,Math.min(1000,weight.applyAsInt(item)));
        if(total<=0)return -1;
        int roll=rng.applyAsInt(total);
        for(int i=0;i<pool.size();i++){roll-=Math.max(1,Math.min(1000,weight.applyAsInt(pool.get(i))));if(roll<0)return i;}
        return pool.size()-1;
    }
    static DreadRules.Event choose(long day,boolean night,boolean dim,boolean voice,boolean familiar,boolean near,boolean physical,
            DreadRules.Event last,DreadRules.Event earlier,ToIntFunction<DreadRules.Event> frequency,IntUnaryOperator rng){
        var pool=new ArrayList<DreadRules.Event>();
        pool.add(DreadRules.Event.AUDIO);
        if(day>=2){
            pool.add(DreadRules.Event.TRACE);pool.add(DreadRules.Event.GLIMPSE);pool.add(DreadRules.Event.UNFULFILLED);
            if(voice)pool.add(DreadRules.Event.VOICE);if(near)pool.add(DreadRules.Event.NEAR_MISS);
            if(familiar&&day>=3)pool.add(DreadRules.Event.FAMILIAR);
        }
        if(physical&&day>=3){
            if(night)pool.add(DreadRules.Event.NIGHT_PATROL);else if(dim)pool.add(DreadRules.Event.DIM_HUNT);
        }
        pool.removeIf(e->e==last&&(e!=DreadRules.Event.AUDIO||e==earlier));
        if(pool.isEmpty())return null;
        return pool.get(weightedIndex(pool,e->{
            int base=switch(e){
                case AUDIO->42;case TRACE->23;case GLIMPSE->6;case UNFULFILLED->10;
                case FAMILIAR->7;case NEAR_MISS->14;case VOICE->2;case NIGHT_PATROL,DIM_HUNT->1;
            };
            if(e==last||e==earlier)base=Math.max(1,base/3);
            return weight(base,frequency.applyAsInt(e));
        },rng));
    }
    public static int surfaceDelay(IntUnaryOperator rng){return 20*20+rng.applyAsInt(30*20+1);}
    static int physicalCooldown(IntUnaryOperator rng){return 25*MINUTE+rng.applyAsInt(25*MINUTE+1);}
    static int patrolDuration(IntUnaryOperator rng){return 45*20+rng.applyAsInt(75*20+1);}
    static int afterPhysical(IntUnaryOperator rng){return 4*MINUTE+rng.applyAsInt(8*MINUTE+1);}
    static boolean threadEligible(long now,long created,long last,int uses){
        return uses>=0&&uses<MAX_THREAD_USES&&now>=created&&now-created>=THREAD_MIN&&now-created<=THREAD_MAX
            &&now>=last&&(uses==0||now-last>=THREAD_GAP);
    }
    static Theme theme(AlmostHumanRules.Kind k){
        return switch(k){
            case LOGGER,REPLANTED_TREE,FRESH_STUMP->Theme.WOOD;
            case ORE_WORK,TUNNEL,STAIRS->Theme.MINING;
            case BUILDER,WARM_FURNACE,CROPS,SHELTER,UNFINISHED->Theme.CAMP;
            default->Theme.TRAVEL;
        };
    }
}
