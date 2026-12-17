package wasthatyou.darkness.events;

public final class PostGrab {
    private PostGrab(){}
    static final int HIGH=PursuerAnimationCatalog.id("standing_high_grab");
    static final double TOWER_RANGE=2.9;
    // Keep the wrist on the outside of the column as it descends.
    static double sideAngle(double distance,double wristRadius){
        double cos=(distance*distance+wristRadius*wristRadius-1.82*1.82)
                /(2*Math.max(.001,distance*wristRadius));
        return Math.min(42,Math.toDegrees(Math.acos(Math.clamp(cos,-1,1))));
    }
    static boolean towerHeight(double dy){return dy>=2&&dy<=5.05;}
    // First rising hand sample near the torso, from grab-anchors.csv.
    static int contact(double dy){return dy<2.75?6:dy<3.8?7:dy<4.55?8:10;}
    static boolean withinClaw(double horizontal,double y,double height){
        return horizontal<=1.85&&y>=-.05&&y<=height+.25;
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
