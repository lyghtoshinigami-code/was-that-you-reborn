package wasthatyou.darkness.events;

/** Pure locomotion controls for the V10 Minecraft rig. */
public final class PursuerMotionPolicy {
    public enum Driver { HOLD, VANILLA, DROP, DIRECT, PATH }
    public static Driver driver(boolean locked,boolean fluid,boolean drop,boolean direct,boolean path){
        if(locked)return Driver.HOLD;
        if(fluid)return Driver.VANILLA;
        if(drop)return Driver.DROP;
        if(path)return Driver.PATH;
        return direct?Driver.DIRECT:Driver.HOLD;
    }
    // Restore the original V10 speed limits while retaining the corrected steering.
    public static final double WALK_STEP=3.5/20.0, RUN_STEP=6.8/20.0, STALK_STEP=2.0/20.0;
    public static final double WALK_MODIFIER=0.80, RUN_MODIFIER=1.47, STALK_MODIFIER=0.48;
    public static final double WALK_RATE=1.55, RUN_RATE=1.05, STALK_RATE=1.0;
    public static final int VISUAL_REPLAN_TICKS=8;
    public static boolean keepVisualRoute(int remaining,double shiftSquared){
        return shiftSquared<=1.0||(remaining>0&&shiftSquared<=4.0);
    }
    public static double navigationSpeed(boolean running,boolean stalking,float yawError){
        return running?RUN_MODIFIER:stalking?STALK_MODIFIER:WALK_MODIFIER;
    }
    /** No distance-dependent slowing. The caller owns the arrival radius. */
    public static double directSpeed(boolean running,float yawError,double distance){
        return running?RUN_MODIFIER:WALK_MODIFIER;
    }
    /** Continuous shortest-arc turn; do not wrap the accumulated entity yaw. */
    public static float directTurnDelta(float current,float target){
        return approach(0,wrap(target-current),24);
    }
    /** Maintain gait speed; only a reversal or actual arrival may stop input. */
    public static double steeringSpeed(boolean running,float yawError,double remaining){
        return remaining<=0.05||Math.abs(wrap(yawError))>=90?0:running?RUN_MODIFIER:WALK_MODIFIER;
    }
    public static float patrolTurnDelta(float current,float target){
        return approach(0,wrap(target-current),16);
    }
    public static double patrolSpeed(boolean stalking,float error){
        return Math.abs(wrap(error))>=90?0:stalking?STALK_MODIFIER:WALK_MODIFIER;
    }
    public static boolean preferPatrolGoal(double distance,float angle){
        return distance>=3.0&&Math.abs(wrap(angle))<=100;
    }
    public static final float TURN_ENTRY_SPEED=3.5f, TURN_PLANT_SPEED=1.5f;
    public static final int TURN_ENTRY_WINDOW=6;
    private PursuerMotionPolicy(){}
    /** Require recent momentum and braking before playing the planted turn. */
    public static boolean predatoryTurn(float speed,int ticksSinceFast,float yawChange){
        return speed>=0&&speed<=TURN_PLANT_SPEED&&ticksSinceFast>=0&&ticksSinceFast<=TURN_ENTRY_WINDOW
                &&Math.abs(wrap(yawChange))>=65;
    }
    public static float approach(float current,float target,float step){
        return current+Math.max(-step,Math.min(step,target-current));
    }
    public static float wrap(float degrees){
        float v=degrees%360f;
        return v>=180?v-360:v< -180?v+360:v;
    }
    public static float turn(float current,float target,float max){
        return wrap(current+approach(0,wrap(target-current),max));
    }
    public static double cornerLimit(boolean running,float error){
        double angle=Math.abs(wrap(error));
        if(angle>=75)return 0;
        double base=running?RUN_STEP:WALK_STEP;
        return base*Math.max(0,Math.min(1,(75-angle)/55));
    }
    /** Scalar cap cannot change direction or suppress a positive legal step. */
    public static double capFactor(double horizontal,double cap){
        return horizontal<=cap||horizontal<0.000001?1:cap/horizontal;
    }
    public static boolean runningVisual(boolean previous,boolean requested,double step){
        return requested&&step>=(previous?0.105:0.14);
    }
}
