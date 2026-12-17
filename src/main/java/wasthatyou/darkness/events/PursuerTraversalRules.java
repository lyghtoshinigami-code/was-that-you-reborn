package wasthatyou.darkness.events;

/** Experimental level traversal. Constants describe only Minecraft movement. */
public final class PursuerTraversalRules {
    private PursuerTraversalRules(){}
    public static final int NONE=0, ALIGN=1, ENTER=2, CRAWL=3, FAST=4, EXIT=5;
    // Clearance for genuine two-block tunnels, including side-wall tolerance.
    public static final float CRAWL_WIDTH=1.94f, CRAWL_HEIGHT=1.90f;
    public static final int ENTER_TICKS=24, EXIT_TICKS=24, MAX_LENGTH=12, TIMEOUT_TICKS=220;
    public static final double ALIGN_EPS=.003, ALIGN_STEP=.10, CRAWL_STEP=.12, FAST_STEP=.20;
    private static final String[] PREVIEWS={"crawl_enter","crawl_loop","crawl_fast","crawl_exit","leap_up","ledge_grab","pull_up","drop_down","deliberate_descent"};
    public static int previewId(String name){
        for(int i=0;i<PREVIEWS.length;i++)if(PREVIEWS[i].equals(name))return i+1;
        return 0;
    }
    public static String previewName(int id){return id>0&&id<=PREVIEWS.length?PREVIEWS[id-1]:null;}
    public static boolean previewLoops(int id){return id==2||id==3;}
    public static boolean small(int stage){return stage==CRAWL||stage==FAST||stage==EXIT;}
    // Umbra hoof span is 1.478 blocks in the neutral rig. Vanilla uses one
    // AABB for collision and gravity; keep navigation's two-cell clearance.
    public static final float STANDING_COLLISION_WIDTH=1.50f;
    // Never widen while changing posture. The planner still requires CRAWL_WIDTH
    // of terrain clearance, independently of this physical collision box.
    public static float collisionWidth(int stage){return STANDING_COLLISION_WIDTH;}
    public static float width(int stage){return small(stage)?CRAWL_WIDTH:PursuerNavigationSize.WIDTH;}
    public static float height(int stage){return small(stage)?CRAWL_HEIGHT:PursuerNavigationSize.HEIGHT;}
    public static boolean moving(int stage){return stage==ALIGN||stage==CRAWL||stage==FAST;}
    public static double step(int stage){
        return stage==ALIGN?ALIGN_STEP:stage==CRAWL?CRAWL_STEP:stage==FAST?FAST_STEP:0;
    }
    public static boolean useful(boolean constrained,boolean standingExit,double initial,double remaining){
        return constrained&&standingExit&&Double.isFinite(initial)&&Double.isFinite(remaining)&&remaining+.5<initial;
    }
}
