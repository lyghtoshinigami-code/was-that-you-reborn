package wasthatyou.darkness.events;

/** Pure locomotion controls for the V10 Minecraft rig. */
public final class PursuerMotionPolicy {
    public static final double WALK_STEP=3.5/20.0, RUN_STEP=6.8/20.0;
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
        return requested&&step>=(previous?0.09:0.12);
    }
}
