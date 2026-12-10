package wasthatyou.darkness;

/** Presentation-only gait selection using actual horizontal motion. */
public final class PursuitCadence {
    private boolean running;
    private int fastTicks, slowTicks, remaining;
    public boolean running(){return running;}
    public void reset(){running=false;fastTicks=0;slowTicks=0;remaining=0;}
    public static boolean fast(double distance,boolean sprinting){
        return Double.isFinite(distance) && distance<=1.5
                && (distance>=0.25 || (sprinting && distance>=0.13));
    }
    public boolean tick(double distance,boolean sprinting,int jitter){
        if(fast(distance,sprinting)){fastTicks++;slowTicks=0;}
        else{slowTicks++;fastTicks=0;}
        if(!running && fastTicks>=2){running=true;remaining=Math.min(remaining,2);}
        if(running && slowTicks>=4){running=false;remaining=Math.max(remaining,5);}
        if(--remaining>0)return false;
        remaining=(running?10:21)+Math.max(-2,Math.min(2,jitter));
        return true;
    }
}
