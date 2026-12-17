package wasthatyou.darkness.events;

/** Game-only movement and light thresholds shared with the presentation. */
public final class PursuerHuntRules {
    public static final double RUN_SPEED=2.05, PATROL_SPEED=0.75;
    public static final double V9_WALK_BLOCKS_PER_SECOND=3.5,V9_GALLOP_BLOCKS_PER_SECOND=8.5;
    public static double v9Step(boolean running){return (running?V9_GALLOP_BLOCKS_PER_SECOND:V9_WALK_BLOCKS_PER_SECOND)/20.0;}
    public static final double SIGHT_RANGE=25.0, ATTACK_RANGE=2.1, REPEL_RANGE=3.2;
    public static final int STEP_HEARING=50, ACTION_HEARING=50, ROAM_RADIUS=64, ROAM_HEIGHT=64;
    public static final double ROAR_RANGE=10.0;
    public static final double VISION_DOT=-0.25; // broad peripheral vision, not vision directly behind
    public static final int HEARING_SAMPLE_TICKS=2;
    public static final double UPRIGHT_HEARING_MULTIPLIER=2.0;
    public static double hearingMultiplier(boolean listeningUpright){return listeningUpright?UPRIGHT_HEARING_MULTIPLIER:1.0;}
    public static int hearingRange(boolean step,boolean sprinting){return step&&!sprinting?STEP_HEARING:ACTION_HEARING;}
    public static final int ATTACK_COOLDOWN=24, REPATH_TICKS=5;
    public static final double V9_STEP_HEIGHT=1.0;
    public static final int SWIPE_TICKS=32,IMPACT_TICK=13;
    public static boolean impact(int remaining){return remaining==SWIPE_TICKS-IMPACT_TICK;}
    static final double SWIPE_MAX_BOTTOM=2.0;
    public static boolean swipe(double horizontalSquared,double bottom,double top,double facingDot){
        return horizontalSquared>=0&&horizontalSquared<=9&&bottom<=SWIPE_MAX_BOTTOM&&top>=-0.35
            &&(horizontalSquared<=0.16||facingDot>=0.10);
    }
    private PursuerHuntRules(){}
    public static float modelYaw(float relativeYaw,float progress){
        float t=Math.max(0,Math.min(1,progress));
        t=t*t*(3-2*t);
        return (-relativeYaw*t+3)*(float)(Math.PI/180.0);
    }
    public static boolean avoidPatrol(int light,int safe){return !PursuerLightRules.passable(light,safe);}
    public static boolean repel(int ownLight,int targetLight,double distance,int safe){
        return PursuerLightRules.directlyRepelled(ownLight,safe);
    }
    public static boolean attack(double horizontalDistance,double verticalDistance,boolean visible){
        return visible&&horizontalDistance<=ATTACK_RANGE&&Math.abs(verticalDistance)<=1.65;
    }
}
