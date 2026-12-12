package wasthatyou.darkness;

import java.util.Random;

public final class TerrorCues {
    private TerrorCues() {}
    public static final int HUSH_TICK = DarknessRules.FATAL_TICKS-10;
    public static final int HEART_START = 100;
    public static final int TENSION_START = 130;
    public static final int OVERTONE_START = 1;
    public static int manifestationTick(long seed){return 80+new Random(seed).nextInt(51);}
    public static boolean presenceAllowed(int exposure,int start){return exposure>=start && exposure<HUSH_TICK;}
    public record Schedule(int first,int second,int third) {
        public int at(int i) { return switch(i){case 0->first;case 1->second;case 2->third;default->Integer.MAX_VALUE;}; }
    }
    public static Schedule schedule(long seed){
        var r=new Random(seed);
        return new Schedule(80+r.nextInt(61),190+r.nextInt(81),320+r.nextInt(91));
    }
    public static int lateCue(long seed){return 460+new Random(seed).nextInt(81);}
    private static double unit(double x){return Math.max(0,Math.min(1,x));}
    private static double smooth(double x){x=unit(x);return x*x*(3-2*x);}
    public static final int CLIMAX_START=DarknessRules.FATAL_TICKS-200;
    public static final int REPEL_FADE_TICKS=73;
    public static double fadeGain(int remaining,int duration){
        return duration<=0?0:unit(remaining/(double)duration);
    }
    public static double climax(double exposure){
        return smooth((exposure-CLIMAX_START)/(HUSH_TICK-(double)CLIMAX_START));
    }
    public static float foregroundGain(float base,int exposure){
        return Math.min(0.72f,base*(1.0f+0.30f*(float)climax(exposure)));
    }
    public static double worldGain(double exposure){
        double p=unit(exposure/DarknessRules.FATAL_TICKS);
        return 0.01+0.99*Math.pow(1-p,2.25);
    }
    public static double tremor(double exposure){return smooth((exposure-60)/(HUSH_TICK-60.0));}
    public static int heartbeatInterval(int exposure){
        return (int)Math.round(30-21*unit((exposure-HEART_START)/(double)(HUSH_TICK-HEART_START)));
    }
    public static boolean finalHush(int exposure){return exposure>=HUSH_TICK && exposure<DarknessRules.FATAL_TICKS;}
    public static boolean heartbeat(int exposure){return exposure>=HEART_START && exposure<HUSH_TICK;}
    public static double tensionGain(double exposure){
        if(exposure<TENSION_START || exposure>=HUSH_TICK)return 0;
        return 0.035+0.10*smooth((exposure-TENSION_START)/(HUSH_TICK-(double)TENSION_START));
    }
    public static double overtoneGain(double exposure){
        if(exposure<OVERTONE_START || exposure>=HUSH_TICK)return 0;
        return 0.34+0.12*smooth((exposure-OVERTONE_START)/(HUSH_TICK-(double)OVERTONE_START))+0.14*climax(exposure);
    }
    public static double overtonePitch(double exposure){
        return 0.60+0.13*smooth((exposure-OVERTONE_START)/(HUSH_TICK-(double)OVERTONE_START));
    }
    public static double sway(double time){return 0.66*Math.sin(time*0.72)+0.34*Math.sin(time*1.39);}
}
