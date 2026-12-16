package wasthatyou.darkness.events;

/** Actual propagated light only; unrelated to the visual lightmap and exposure recovery. */
public final class PursuerLightRules {
    public static final int REPEL_DEFAULT=12, BOUNDARY_DEFAULT=400;
    private PursuerLightRules(){}
    public static int tolerance(long day){
        return day<=1?7:day==2?8:day<=4?9:10;
    }
    /** Ordinary pursuit crosses torchlight. Hard body repulsion remains a separate rule. */
    public static int huntTolerance(int adapted,int repel,boolean acoustic){
        return acoustic?adapted:Math.max(adapted,repel-1);
    }
    public static boolean passable(int light,int tolerance){return light<=tolerance;}
    /** Never cross from allowed light into forbidden light; exposure permits only retreat. */
    public static boolean canMove(int from,int to,int tolerance,int repel){
        if(to>=repel)return false;
        return to<=tolerance||from>tolerance&&to<=from;
    }
    public static boolean canAttack(int bodyLight,int playerLight,int tolerance){return bodyLight<=tolerance&&playerLight<=tolerance;}
    // A fixed step can miss the instant one corner enters the next light
    // cell before the other corner leaves. Partition the leg at voxel faces.
    public static double nextFace(double start,double delta,double t){
        if(Math.abs(delta)<1e-9)return 1;
        double value=start+t*delta;
        double face=delta>0?Math.floor(value+1e-7)+1:Math.ceil(value-1e-7)-1;
        double next=(face-start)/delta;
        return next>t?Math.min(1,next):1;
    }
    public static double nextFootprintChange(double axis,double delta,double r,double t){
        return Math.min(nextFace(axis,delta,t),Math.min(nextFace(axis-r,delta,t),nextFace(axis+r,delta,t)));
    }
    // Keep a dim visible edge, not the deepest black; zero is only a fallback.
    public static int edgeRank(int light,int tolerance){
        if(light<0||light>tolerance)return Integer.MAX_VALUE;
        return light==0?tolerance+1:light;
    }
    public static boolean edgeInvaded(int settledLight,int currentLight,int tolerance){
        return currentLight>tolerance||currentLight>=settledLight+2;
    }
    public static boolean canResumeHunt(boolean evidence,int bodyLight,int targetLight,int tolerance){
        return evidence&&canAttack(bodyLight,targetLight,tolerance);
    }
    public static boolean shouldDepart(int elapsed,int timeout,boolean evidence){
        return elapsed>=(evidence?2*timeout:timeout);
    }
    public static final int CORNERED_ESCAPE_FAILURES=2;
    public static boolean cornered(boolean inLava,int bodyLight,int tolerance,int failedEscapes){
        return inLava||bodyLight>tolerance&&failedEscapes>=CORNERED_ESCAPE_FAILURES;
    }
    public static boolean directlyRepelled(int bodyLight,int threshold){return bodyLight>=threshold;}
    public static boolean adaptedTorchCrossing(int previous,int current,int tolerance,boolean moved,boolean torchLight){
        return tolerance>=10&&moved&&previous<=7&&current>7&&current<=10&&torchLight;
    }
}
