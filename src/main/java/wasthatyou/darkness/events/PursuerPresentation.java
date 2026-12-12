package wasthatyou.darkness.events;

/** Timing follows the authored V5.1 animation, not the exposure timer. */
public final class PursuerPresentation {
    public static final int RECOIL_TICKS=48, DISSOLVE_TICKS=25, END_TICK=RECOIL_TICKS+DISSOLVE_TICKS;
    private PursuerPresentation(){}
    // Render starts the cue immediately; tick fallback handles a body outside the camera.
    public static boolean recoilAudioDue(int age,boolean rendering){return age>=0&&age<=4&&(rendering||age>=2);}
    public static float visibleScale(float age){
        if(age<=RECOIL_TICKS)return 1.0f;
        float t=Math.min(1.0f,(age-RECOIL_TICKS)/DISSOLVE_TICKS);
        return 1.0f-t*t*(3.0f-2.0f*t);
    }
    public static int smokeCount(int age){
        if(age<36||age>=END_TICK)return 0;
        return age%2==0?(age<RECOIL_TICKS?4:9):0;
    }
    public static int stepInterval(boolean running){return running?10:15;}
}
