package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** World-wide optional encounter cadence; it never controls lethal exposure or combat. */
public final class DreadRules {
    private DreadRules(){}
    public enum Event { AUDIO, TRACE, GLIMPSE, NIGHT_PATROL, DIM_HUNT, VOICE, FAMILIAR, UNFULFILLED, NEAR_MISS }
    public static final int SECOND=20, DAY=24000;
    public static int initialDelay(IntUnaryOperator rng){return 60*SECOND+rng.applyAsInt(91*SECOND);}
    public static int retryDelay(IntUnaryOperator rng){return 20*SECOND+rng.applyAsInt(31*SECOND);}
    public static int recoveryDelay(){return 90*SECOND;}
    public static int afterEvent(Event event,IntUnaryOperator rng){
        // True calm: sometimes one to three days of active game time without optional events.
        int roll=rng.applyAsInt(100);
        if(roll<(event==Event.GLIMPSE||event==Event.NIGHT_PATROL||event==Event.DIM_HUNT||event==Event.VOICE||event==Event.FAMILIAR||event==Event.NEAR_MISS?35:18))
            return DAY+rng.applyAsInt(2*DAY+1);
        if(roll<47)return 4*60*SECOND+rng.applyAsInt(6*60*SECOND+1);
        return 80*SECOND+rng.applyAsInt(121*SECOND);
    }
    private static void add(List<Event> pool,Event e,int weight,Event last,Event earlier){
        if(e==last&&(e!=Event.AUDIO||e==earlier))return;
        // Two-event recency memory, without exhausting the eligible pool.
        int n=e==earlier||e==last?Math.max(1,weight/3):weight;
        for(int i=0;i<n;i++)pool.add(e);
    }
    public static Event choose(long day,boolean night,boolean dimHunt,Event last,Event earlier,IntUnaryOperator rng){
        return choose(day,night,dimHunt,false,last,earlier,rng);
    }
    public static Event choose(long day,boolean night,boolean dimHunt,boolean voice,Event last,Event earlier,IntUnaryOperator rng){
        return choose(day,night,dimHunt,voice,false,false,last,earlier,rng);
    }
    static Event choose(long day,boolean night,boolean dimHunt,boolean voice,boolean familiar,boolean falseComfort,Event last,Event earlier,IntUnaryOperator rng){
        return choose(day,night,dimHunt,voice,familiar,falseComfort,false,last,earlier,rng);
    }
    static Event choose(long day,boolean night,boolean dimHunt,boolean voice,boolean familiar,boolean falseComfort,boolean nearMiss,Event last,Event earlier,IntUnaryOperator rng){
        List<Event> pool=new ArrayList<>();
        add(pool,Event.AUDIO,65,last,earlier);
        if(day>=2){
            add(pool,Event.TRACE,19,last,earlier);
            add(pool,Event.GLIMPSE,4,last,earlier);
            if(voice)add(pool,Event.VOICE,3,last,earlier);
            if(nearMiss)add(pool,Event.NEAR_MISS,12,last,earlier);
            if(falseComfort){
                add(pool,Event.UNFULFILLED,8,last,earlier);
                if(familiar&&day>=3)add(pool,Event.FAMILIAR,10,last,earlier);
            }
        }
        if(night)add(pool,Event.NIGHT_PATROL,4,last,earlier);
        if(dimHunt&&!night)add(pool,Event.DIM_HUNT,2,last,earlier);
        // Day one can offer only sound. Skip an opportunity rather than repeating it immediately.
        return pool.isEmpty()?null:pool.get(rng.applyAsInt(pool.size()));
    }
    public static int glimpseDuration(IntUnaryOperator rng){return 20+rng.applyAsInt(26);}
}
