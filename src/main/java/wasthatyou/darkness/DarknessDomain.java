package wasthatyou.darkness;

import java.util.random.RandomGenerator;

/** Pure server-side exposure and encounter state machine. All time units are game ticks. */
public final class DarknessDomain {
    public static final int DARK=0,CLOSE=1,PERIPHERAL=2,DISTANT=3,SAFE=4;
    private DarknessDomain(){}

    public record Balance(int closeMax,int peripheralMax,int distantMax,
            int slowRecovery,int fastRecovery,int safeRecovery,int solarClearMin,
            int adaptDayOne,int adaptDayTwo,int cooldownMin,int cooldownMax) {
        public Balance {
            if(closeMax<1||closeMax>=peripheralMax||peripheralMax>=distantMax||distantMax>=15
                    ||slowRecovery<1||fastRecovery<slowRecovery||safeRecovery<fastRecovery
                    ||safeRecovery>DarknessRules.FATAL_TICKS||solarClearMin<=distantMax||solarClearMin>15
                    ||adaptDayOne<0||adaptDayTwo<adaptDayOne||adaptDayTwo>100000
                    ||cooldownMin<100||cooldownMax<cooldownMin||cooldownMax>12000)
                throw new IllegalArgumentException("Invalid darkness balance");
        }
        public int safeMin(){return distantMax+1;}
        public int band(int light){
            if(light<=0)return DARK;
            if(light<=closeMax)return CLOSE;
            if(light<=peripheralMax)return PERIPHERAL;
            if(light<=distantMax)return DISTANT;
            return SAFE;
        }
        public int tolerance(long worldTicks){
            return wasthatyou.darkness.events.PursuerLightRules.tolerance(1+Math.max(0,worldTicks)/24000L);
        }
    }
    public static final Balance DEFAULT=new Balance(3,7,11,1,4,40,12,3,7,300,600);

    public record State(int exposure,int light,int band,int tolerance,int window,int cooldown,
                        boolean resolved,boolean started,boolean carryUsed) {
        public static State initial(Balance b){return new State(0,15,SAFE,b.closeMax(),0,b.cooldownMin(),false,false,false);}
        public boolean partialPresence(){return band>DARK&&band<SAFE&&window>0;}
    }
    public record Transition(State state,boolean repel,boolean fatal,boolean escape){}

    public static int recover(int previous,boolean eligible,int band,int solar,Balance b){
        if(!eligible||solar>=b.solarClearMin())return 0;
        int value=Math.max(0,Math.min(DarknessRules.FATAL_TICKS,previous));
        return switch(band){
            case DARK -> Math.min(DarknessRules.FATAL_TICKS,value+1);
            case CLOSE -> value;
            case PERIPHERAL -> Math.max(0,value-b.slowRecovery());
            case DISTANT -> Math.max(0,value-b.fastRecovery());
            default -> Math.max(0,value-b.safeRecovery());
        };
    }

    public static Transition step(State old,boolean eligible,int block,int solar,
                                  long worldTicks,Balance b,RandomGenerator random,boolean allowRepel){
        if(!eligible)return new Transition(State.initial(b),false,false,false);
        int light=Math.max(0,Math.min(15,Math.max(block,solar)));
        int band=b.band(light), tolerance=b.tolerance(worldTicks);
        int exposure=recover(old.exposure(),true,band,solar,b);
        boolean reachedSafe=!old.resolved()&&old.started()&&old.exposure()>0
                &&old.band()!=SAFE&&band==SAFE;
        boolean repel=allowRepel&&!old.resolved()&&DarknessRules.lateExposure(old.exposure())
                &&old.light()<DarknessRules.CAVE_REPEL_LIGHT
                &&block>=DarknessRules.CAVE_REPEL_LIGHT&&solar<DarknessRules.CAVE_REPEL_LIGHT;
        boolean escape=reachedSafe&&!repel;
        int cooldown=Math.max(0,old.cooldown()-1),window=Math.max(0,old.window()-1);
        boolean carry=exposure>0&&old.carryUsed();
        if(band==DARK||band==SAFE||repel)window=0;
        else if(window==0){
            boolean continuation=old.band()==DARK&&old.exposure()>=80&&!carry;
            if(cooldown==0||continuation){
                // Bounded episodes; transitions never reset the cooldown.
                window=switch(band){case CLOSE->60+random.nextInt(41);
                    case PERIPHERAL->35+random.nextInt(26);default->20+random.nextInt(21);};
                int multiplier=band;
                cooldown=window+multiplier*random.nextInt(b.cooldownMin(),b.cooldownMax()+1);
                if(continuation)carry=true;
            }
        }
        var state=new State(exposure,light,band,tolerance,window,cooldown,
                exposure>0&&(old.resolved()||reachedSafe||repel),exposure>0&&(old.started()||exposure>=30),carry);
        return new Transition(state,repel,band==DARK&&exposure>=DarknessRules.FATAL_TICKS,escape);
    }
}
