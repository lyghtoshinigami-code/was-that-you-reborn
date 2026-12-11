package wasthatyou.darkness;

/** Presentation-only gait selection using actual horizontal motion. */
public final class PursuitCadence {
    private boolean running;
    private int fastTicks, slowTicks, remaining;
    public boolean running(){return running;}
    public void reset(){running=false;fastTicks=0;slowTicks=0;remaining=0;}
    public static boolean fast(double distance,boolean sprinting){
        return Double.isFinite(distance) && distance<=1.5
                && (distance>=0.26 || (sprinting && distance>=0.025));
    }
    public boolean tick(double distance,boolean sprinting,int jitter){
        if(fast(distance,sprinting)){fastTicks++;slowTicks=0;}
        else{slowTicks++;fastTicks=0;}
        if(!running && fastTicks>=1){running=true;remaining=Math.min(remaining,1);}
        if(running && slowTicks>=3){running=false;remaining=Math.max(remaining,5);}
        if(--remaining>0)return false;
        remaining=(running?8:22)+Math.max(-1,Math.min(1,jitter));
        return true;
    }
}
