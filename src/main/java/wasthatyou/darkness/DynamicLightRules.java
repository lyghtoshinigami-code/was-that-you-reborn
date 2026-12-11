package wasthatyou.darkness;
/** Functional carried light: falloff, obstruction and event mask. No visual brightness inputs. */
public final class DynamicLightRules {
    private DynamicLightRules(){}
    public static int contribution(int emission,double distance,boolean clear,boolean masked){
        if(masked||!clear||!Double.isFinite(distance)||distance<0)return 0;
        return Math.max(0,Math.min(15,emission)-(int)Math.floor(distance));
    }
}
