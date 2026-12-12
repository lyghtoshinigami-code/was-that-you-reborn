package wasthatyou.darkness.events;

public final class EncounterRules{
    public static final int NONE=0,BLACKOUT=1,DEAD_SILENCE=2;
    public static final int DURATION=600,RADIUS=12,HALF_HEIGHT=6,SILENCE_INTRO_TICKS=75;
    public static final long INITIAL_DELAY=3600,COOLDOWN=12000;
    private EncounterRules(){}
    public static int available(long gameTime,boolean heard,boolean powerless,boolean survived){
        long day=Math.max(0,gameTime)/24000;
        if(!heard||day<3)return NONE;
        if(powerless&&survived&&day>=7)return DEAD_SILENCE;
        return BLACKOUT;
    }
    public static boolean audible(double distance,boolean quiet,double radius){
        return !quiet&&Double.isFinite(distance)&&distance>=0&&distance<=radius;
    }
}
