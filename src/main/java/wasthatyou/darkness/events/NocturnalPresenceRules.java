package wasthatyou.darkness.events;

/** Nighttime patrol, close attention and transition to ordinary hunting. */
public final class NocturnalPresenceRules {
    public static final int RETRY_TICKS=20;
    public static final double MIN_ORBIT=7,MAX_ORBIT=15;
    public static final double CLOSE_FOCUS=7;
    public static final int HUNT_DELAY=30;
    private NocturnalPresenceRules(){}
    public static boolean closeFocus(double distance,boolean clear){
        return clear&&distance<=CLOSE_FOCUS;
    }
    public static int threatTicks(int previous,boolean close,boolean vulnerable){
        return close&&vulnerable?Math.min(HUNT_DELAY,previous+1):0;
    }
    public static boolean readyToHunt(int ticks){return ticks>=HUNT_DELAY;}
    public static boolean night(long time){
        long day=Math.floorMod(time,24000L);
        return day>=13000&&day<23000;
    }
    public static boolean canObserve(double distance,boolean clear,int cooldown){
        return cooldown<=0&&clear&&orbitDistance(distance);
    }
    public static boolean orbitDistance(double distance){
        return distance>=MIN_ORBIT&&distance<=MAX_ORBIT;
    }
}
