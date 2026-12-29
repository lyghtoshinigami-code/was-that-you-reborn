package wasthatyou.darkness;

/** Pure encounter handoff: exposure is unchanged until a real entity takes over. */
public final class WhereLightEnds {
    private WhereLightEnds(){}
    public static final int RETRY_TICKS=20,SURFACE_TICKS=200;
    public static boolean takesExposure(boolean body,boolean ambient,boolean special){
        return special||(body&&!ambient);
    }
    public static int surfaceExposure(int old,int light,boolean suppressed){return surfaceExposure(old,light,suppressed,SURFACE_TICKS);}
    public static int surfaceExposure(int old,int light,boolean suppressed,int threshold){return suppressed||light>0?0:Math.min(Math.max(1,threshold),Math.max(0,old)+1);}
    public static boolean surface(int feetY,int terrainY,int sky){
        return feetY>=terrainY-1||sky>=8;
    }
    public enum Limit { WAIT_FOR_BODY, PHYSICAL, CAVE_FATAL }
    public static Limit atLimit(boolean surface,boolean physical){
        return physical?Limit.PHYSICAL:Limit.WAIT_FOR_BODY;
    }
}
