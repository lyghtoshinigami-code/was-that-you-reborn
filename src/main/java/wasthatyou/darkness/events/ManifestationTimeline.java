package wasthatyou.darkness.events;

/** One authoritative 150-tick clock; all presentation derives from elapsed server ticks. */
public final class ManifestationTimeline {
    public static final int DURATION=150, PARTICLE_CAP=180;
    private ManifestationTimeline(){}
    public static int age(int remaining){return Math.max(0,Math.min(DURATION,DURATION-remaining));}
    public static int phase(int age){return age<24?0:age<56?1:age<84?2:age<110?3:age<130?4:5;}
    public static float eyes(int age){return Math.max(0,Math.min(1,(age-110)/20f));}
    public static int density(int age){return switch(phase(age)){case 0->7;case 1->6;case 2->4;case 3->0;case 4->2;default->1;};}
    public static int cue(int age){return switch(age){case 0->0;case 24->1;case 56->2;case 110->3;case 141->4;default->-1;};}
    public static int allowance(int live,int wanted){return Math.max(0,Math.min(wanted,PARTICLE_CAP-live));}
}
