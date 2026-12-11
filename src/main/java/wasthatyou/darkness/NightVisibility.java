package wasthatyou.darkness;

/** Client presentation only. Never feed these values into exposure, recovery or repulsion. */
public final class NightVisibility {
    public static final double DEFAULT_OPEN=0.075, DEFAULT_CAVE=0.008, DEFAULT_BLACKOUT=0.012, DEFAULT_SILENCE=0.004;
    private NightVisibility(){}
    public static double clamp(double value,double fallback){
        return Double.isFinite(value)?Math.max(0,Math.min(0.20,value)):fallback;
    }
    public static double floor(int sky,long time,double open,double cave,int encounter,double blackout,double silence){
        if(encounter==2)return silence;
        if(encounter==1)return blackout;
        double t=Math.max(0,Math.min(1,sky/15.0));
        return cave+(open-cave)*Math.pow(t,2.2)*(1-DarknessRules.daylight(time));
    }
    public static double cap(int block,int sky,long time,double floor,int encounter){
        double b=Math.pow(Math.max(0,Math.min(15,block))/15.0,0.85);
        double natural=encounter==0?Math.pow(Math.max(0,Math.min(15,sky))/15.0,1.35)*DarknessRules.daylight(time):0;
        return Math.min(1,floor+(1-floor)*b+natural);
    }
    public static int channel(int value,int peak,int lower,int upper){
        if(peak>upper)return value*upper/peak;
        if(peak<lower)return peak==0?lower:value*lower/peak;
        return value;
    }
}
