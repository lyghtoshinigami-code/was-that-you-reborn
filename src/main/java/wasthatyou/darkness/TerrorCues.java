package wasthatyou.darkness;

import java.util.Random;

public final class TerrorCues {
    private TerrorCues() {}
    public record Schedule(int first, int second, int third) {
        public int at(int i) { return switch(i){case 0->first;case 1->second;case 2->third;default->Integer.MAX_VALUE;}; }
    }
    public static Schedule schedule(long seed) {
        var r=new Random(seed);
        return new Schedule(150+r.nextInt(121),380+r.nextInt(161),650+r.nextInt(181));
    }
    private static double smooth(double x){x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);}
    public static double worldGain(double exposure) {
        return 1-0.96*smooth((exposure-80)/820);
    }
    public static double tremor(double exposure) { return smooth((exposure-100)/850); }
    public static int heartbeatInterval(int exposure) {
        return (int)Math.round(26-14*smooth((exposure-480)/700.0));
    }
    public static boolean heartbeat(int exposure) { return exposure>=480 && exposure<DarknessRules.FATAL_TICKS; }
    public static double sway(double time) {
        return 0.66*Math.sin(time*0.72)+0.34*Math.sin(time*1.39);
    }
}
