package wasthatyou.darkness.events;

/** Ambient nighttime patrol, separate from the normal hunt. */
public final class NocturnalPresenceRules {
    public static final int RETRY_TICKS=20;
    public static final double MIN_ORBIT=7,MAX_ORBIT=15;
    private NocturnalPresenceRules(){}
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
