package wasthatyou.fragilelight;

/** Per-night qualification, kept separate from Minecraft event plumbing. */
public final class AnotherMorningRules {
    public static final int PATROL_TICKS=40;
    private AnotherMorningRules(){}
    public record Attempt(long time,boolean threatened,int patrolTicks,boolean slept){}
    public static boolean night(long time){
        long phase=Math.floorMod(time,24000L);
        return phase>=13000&&phase<23000;
    }
    private static boolean sameNight(Attempt old,long time){
        return old!=null&&night(old.time())&&night(time)&&
            Math.floorDiv(time,24000L)==Math.floorDiv(old.time(),24000L)&&time>=old.time()&&time-old.time()<=20;
    }
    public static Attempt sample(Attempt old,long time,boolean patrolling,boolean grabbed,boolean sleeping){
        if(!night(time))return null;
        boolean same=sameNight(old,time);
        int patrol=patrolling?Math.min(PATROL_TICKS,(same?old.patrolTicks():0)+1):0;
        boolean threatened=grabbed||patrol>=PATROL_TICKS||same&&old.threatened();
        return new Attempt(time,threatened,patrol,sleeping);
    }
    public static Attempt attacked(Attempt old,long time){
        if(!night(time))return old;
        boolean same=sameNight(old,time);
        return new Attempt(time,true,same?old.patrolTicks():0,same&&old.slept());
    }
    public static boolean survived(Attempt old,long time){
        if(old==null||!old.threatened()||!night(old.time())||night(time)||time<old.time())return false;
        long phase=Math.floorMod(time,24000L);
        boolean continuous=time-old.time()<=20;
        boolean sleptThrough=old.slept()&&Math.floorDiv(time,24000L)==Math.floorDiv(old.time(),24000L)+1&&phase<1000;
        return (phase>=23000||phase<1000)&&(continuous||sleptThrough);
    }
}
