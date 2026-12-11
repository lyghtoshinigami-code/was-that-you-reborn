package wasthatyou.darkness;

/** Visual atmosphere only. Does not change server exposure or emitted light. */
public final class AtmosphereRules {
    private AtmosphereRules() {}
    public record FogRange(float start, float end) {}
    private static double unit(double x) { return Math.max(0, Math.min(1, x)); }
    private static double smooth(double x) { x = unit(x); return x*x*(3-2*x); }
    public static double night(long dayTime) {
        return 1.0 - DarknessRules.daylight(dayTime);
    }
    public static double density(long dayTime, int sky, int block, double exposure) {
        double shelter = 1.0 - smooth(sky / 4.0);
        double localLight = unit(block / 15.0);
        double ambient = Math.max(night(dayTime)*0.78, shelter*0.24) * (1.0-0.65*localLight);
        return Math.max(ambient, smooth(exposure / DarknessRules.FATAL_TICKS)*0.95);
    }
    public static FogRange fog(float start, float end, double density, double strength) {
        if (!Float.isFinite(start) || !Float.isFinite(end) || end <= start || end <= 8)
            return new FogRange(start,end);
        double amount = unit(density)*unit(strength);
        if (amount <= 0) return new FogRange(start,end);
        double target = Math.min(end, 112 - 100*unit(density));
        float nextEnd = (float)(end + (target-end)*amount);
        float targetStart = Math.min(start, nextEnd*0.42f);
        float nextStart = Math.min(nextEnd-0.1f, (float)(start+(targetStart-start)*amount));
        return new FogRange(nextStart,nextEnd);
    }
    /** Independent ambient darkness, nearby presence and accumulated pressure. */
    public static double proximity(double distance,double freshness){
        return smooth(1.0-Math.max(0,distance)/10.0)*unit(freshness);
    }
    public static double vignette(int light,int safeMin,double exposure,double proximity,boolean reduced){
        double darkness=unit(1.0-light/(double)Math.max(1,safeMin));
        double ambient=0.60*Math.pow(darkness,0.85);
        double presence=0.48*unit(proximity)*Math.sqrt(darkness);
        double pressure=0.72*smooth(exposure/DarknessRules.FATAL_TICKS);
        double combined=1.0-(1.0-ambient)*(1.0-presence)*(1.0-pressure);
        return unit(combined)*(reduced?0.40:1.0);
    }
    public static int dissipationCount(int exposure,double proximity){
        double intensity=unit(exposure/(double)DarknessRules.FATAL_TICKS);
        return 8+(int)Math.round(46*smooth(intensity)+10*unit(proximity));
    }
    /** Trigger a visible exit when sufficient light is reached, even below the safe band. */
    public static boolean dissipates(int oldLight,int newLight,int safeMin,int exposure,boolean presence){
        return (exposure>=20||presence)&&newLight>oldLight&&
            ((oldLight<=3&&newLight>=4)||(oldLight<safeMin&&newLight>=safeMin));
    }
    // Progressive cues, with a restrained slow pulse only after 20 seconds.
    // The reduced mode never pulses.
    public static double warning(double ticks, boolean reduced) {
        double t = Math.max(0, Math.min(DarknessRules.FATAL_TICKS,ticks));
        double base = 0.12*smooth(t/(DarknessRules.FATAL_TICKS/6.0)) + 0.88*smooth(t/DarknessRules.FATAL_TICKS);
        if (reduced) return base*0.35;
        double pulse = 0.035*smooth((t-DarknessRules.FATAL_TICKS*0.5)/(DarknessRules.FATAL_TICKS/6.0))*(0.5+0.5*Math.sin(t*Math.PI/50));
        return unit(base+pulse);
    }
}
