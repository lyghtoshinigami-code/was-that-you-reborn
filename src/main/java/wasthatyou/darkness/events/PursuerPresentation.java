package wasthatyou.darkness.events;

/** Timing follows the authored V5.1 animation, not the exposure timer. */
public final class PursuerPresentation {
    public static final int RECOIL_TICKS=48, DISSOLVE_TICKS=25, END_TICK=RECOIL_TICKS+DISSOLVE_TICKS;
    private PursuerPresentation(){}
    // Render starts the cue immediately; tick fallback handles a body outside the camera.
    public static boolean recoilAudioDue(int age,boolean rendering){return age>=0&&age<RECOIL_TICKS;}
    public static float visibleScale(float age){
        if(age<=RECOIL_TICKS)return 1.0f;
        float t=Math.min(1.0f,(age-RECOIL_TICKS)/DISSOLVE_TICKS);
        return 1.0f-t*t*(3.0f-2.0f*t);
    }
    public static int smokeCount(int age){
        if(age<36||age>=END_TICK)return 0;
        return age%2==0?(age<RECOIL_TICKS?4:9):0;
    }
    /** V1 listening cadence with a smooth return to the authored idle pose. */
    public static float restingTilt(int tick,float partial,boolean investigating){
        float age=Math.floorMod(tick,164)+partial;
        if(investigating)return 0.09f*(float)Math.sin((tick+partial)*0.15);
        if(age>=68)return 0;
        float wave=(float)Math.sin(Math.PI*age/68);
        return 0.16f*wave*wave;
    }
    public static int stepInterval(boolean running){return running?10:15;}
}
