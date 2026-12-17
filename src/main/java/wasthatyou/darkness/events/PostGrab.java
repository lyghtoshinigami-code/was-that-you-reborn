package wasthatyou.darkness.events;

public final class PostGrab {
    private PostGrab(){}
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
