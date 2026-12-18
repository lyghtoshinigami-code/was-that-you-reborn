package wasthatyou.darkness.events;

public final class PostGrab {
    private PostGrab(){}
    static final int HIGH=PursuerAnimationCatalog.id("standing_high_grab");
    static final double FRONT_REACH=1.5;
    static final int BLOCKED_GRACE=24;
    static final double FINGER_REACH=.20;
    // Keep the wrist on the outside of the column as it descends.
    static double sideAngle(double distance,double wristRadius){
        double cos=(distance*distance+wristRadius*wristRadius-FRONT_REACH*FRONT_REACH)
                /(2*Math.max(.001,distance*wristRadius));
        return Math.min(42,Math.toDegrees(Math.acos(Math.clamp(cos,-1,1))));
    }
    // Match the rising hand to the actual player hitbox, including fractional heights.
    // Prefer a torso catch, but allow a catch at the feet at full extension.
    static int contact(double bottom,double height){
        if(bottom<=PursuerHuntRules.SWIPE_MAX_BOTTOM||!GrabAnchors.ready())return -1;
        int best=-1;
        double peak=Double.NEGATIVE_INFINITY,error=Double.POSITIVE_INFINITY;
        for(int tick=1;tick<=PursuerAnimationCatalog.ticks(HIGH);tick++){
            double y=GrabAnchors.at(HIGH,tick,0).y;
            if(y<=peak)continue;
            peak=y;
            if(y+FINGER_REACH<bottom||y>bottom+height)continue;
            double distance=Math.abs(y-(bottom+height*.57));
            if(distance<error){best=tick;error=distance;}
        }
        return best;
    }
    static boolean withinClaw(double horizontal,double y,double height){
        return horizontal<=FRONT_REACH+1e-8&&y>=-FINGER_REACH&&y<=height;
    }
    public static final int FACE=44,ROAR=45,BLACKOUT=46,RELEASE=47,OPEN=32,PEAK=15;
    public static boolean isScene(int scene){return scene>=FACE&&scene<=RELEASE;}
    static int pick(int last,boolean running,boolean dark,int roll){
        int preferred=running?ROAR:dark?BLACKOUT:FACE;
        int candidate=roll<4?preferred:FACE+(roll-4)%4;
        return candidate==last?FACE+Math.floorMod(candidate-FACE+1+roll%3,4):candidate;
    }
    static int next(int scene,int age){
        return age<PursuerAnimationCatalog.ticks(scene)?scene:scene==RELEASE?0:RELEASE;
    }
}
