package wasthatyou.darkness.events;

/** Server perception policy, independent of presentation and world light. */
public final class PursuerPerception {
    private PursuerPerception(){}
    public static boolean confirmVisual(boolean acousticOnly,boolean eligible,boolean inRange,boolean lineOfSight){
        return !acousticOnly&&eligible&&inRange&&lineOfSight;
    }
    public static boolean withinSight(double distanceSquared,double range){
        return Double.isFinite(distanceSquared)&&distanceSquared>=0&&distanceSquared<=range*range;
    }
    public static boolean canAcquire(boolean acousticOnly,boolean eligible,double distanceSquared,boolean lineOfSight,double facingDot){
        return confirmVisual(acousticOnly,eligible,withinSight(distanceSquared,PursuerHuntRules.SIGHT_RANGE),lineOfSight)
                &&Double.isFinite(facingDot)&&facingDot>=PursuerHuntRules.VISION_DOT;
    }
    public static boolean canTrack(boolean acousticOnly,boolean eligible,double distanceSquared,boolean lineOfSight){
        return confirmVisual(acousticOnly,eligible,withinSight(distanceSquared,PursuerHuntRules.SIGHT_RANGE),lineOfSight);
    }
    /** Motion is corroborating evidence for footsteps, not a hidden-player tracking signal.
     * Reject teleport-sized jumps, sneaking, flight and stationary players. */
    public static boolean walkingSample(boolean eligible,boolean sneaking,boolean grounded,double horizontalDistanceSquared){
        return eligible&&!sneaking&&grounded&&Double.isFinite(horizontalDistanceSquared)
                &&horizontalDistanceSquared>=0.0025&&horizontalDistanceSquared<=4.0;
    }
    public static boolean canHear(boolean eligible,boolean withinBounds,double distance,double radius){
        return eligible&&withinBounds&&EncounterRules.audible(distance,false,radius);
    }
    public static float eyeIntensity(boolean acousticOnly,boolean confirmed,boolean repelling,boolean morphing,int targetAge,float partialTick){
        if(acousticOnly||!confirmed||repelling||morphing)return 0;
        if(targetAge<0)return 1;
        float t=Math.max(0,Math.min(1,(targetAge+partialTick)/13f));
        return t*t*(3-2*t);
    }
}
