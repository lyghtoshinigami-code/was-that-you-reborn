package wasthatyou.darkness.events;

/** A bounded presentation-friendly rhythm, never a second movement planner. */
final class PresenceTravelRhythm {
    private float value=1f;
    private boolean wasMoving;
    void reset(){value=1;wasMoving=false;}
    float sample(boolean relaxed,boolean moving,int tick,int seed){
        if(!moving){reset();return 1;}
        if(!relaxed){value=1;wasMoving=true;return 1;}
        if(!wasMoving)value=.90f;
        wasMoving=true;
        // A long-period variation rather than tick-by-tick random jitter.
        double phase=tick*.048+seed*.71;
        float wanted=(float)(.965+.025*Math.sin(phase)+.01*Math.sin(phase*.41));
        value+=Math.max(-.018f,Math.min(.018f,wanted-value));
        return Math.max(.90f,Math.min(1f,value));
    }
    static double nextHeading(double heading,int leg,boolean failed,int seed){
        double sign=Math.floorMod(seed+leg/3,2)==0?1:-1;
        double change=failed?sign*(75+Math.floorMod(seed+leg*13,36)):
            sign*(8+Math.floorMod(seed+leg*11,19));
        return Math.IEEEremainder(heading+change,360);
    }
}
