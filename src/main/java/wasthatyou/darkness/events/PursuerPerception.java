package wasthatyou.darkness.events;

/** Server perception policy, independent of presentation and world light. */
public final class PursuerPerception {
    private PursuerPerception(){}
    public static boolean confirmVisual(boolean acousticOnly,boolean eligible,boolean inRange,boolean lineOfSight){
        return !acousticOnly&&eligible&&inRange&&lineOfSight;
    }
    public static float eyeIntensity(boolean acousticOnly,boolean confirmed,boolean repelling,boolean morphing,int targetAge,float partialTick){
        if(acousticOnly||!confirmed||repelling||morphing)return 0;
        if(targetAge<0)return 1;
        float t=Math.max(0,Math.min(1,(targetAge+partialTick)/13f));
        return t*t*(3-2*t);
    }
}
