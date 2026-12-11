package wasthatyou.darkness;

/** Pure encounter handoff: exposure is unchanged until a real entity takes over. */
public final class WhereLightEnds {
    private WhereLightEnds(){}
    public static final int RETRY_TICKS=20;
    public static boolean surface(int feetY,int terrainY,int sky){
        return feetY>=terrainY-1||sky>=8;
    }
    public enum Limit { WAIT_FOR_BODY, PHYSICAL, CAVE_FATAL }
    public static Limit atLimit(boolean surface,boolean physical){
        return physical?Limit.PHYSICAL:surface?Limit.WAIT_FOR_BODY:Limit.CAVE_FATAL;
    }
}
