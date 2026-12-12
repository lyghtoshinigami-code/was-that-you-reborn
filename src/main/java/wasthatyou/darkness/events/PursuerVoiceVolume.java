package wasthatyou.darkness.events;

/** Stateless PCM energy classification. No audio history or speech recognition. */
public final class PursuerVoiceVolume {
    private PursuerVoiceVolume(){}
    public enum Band {
        SILENCE(0), WHISPER(10), QUIET(20), NORMAL(35), SHOUT(50);
        private final int range;
        Band(int range){this.range=range;}
        public int range(){return range;}
    }
    public static double rmsDb(short[] pcm){
        if(pcm==null||pcm.length==0)return Double.NEGATIVE_INFINITY;
        double sum=0;
        for(short sample:pcm){double x=sample/32768.0;sum+=x*x;}
        return sum==0?Double.NEGATIVE_INFINITY:10.0*Math.log10(sum/pcm.length);
    }
    public static Band classify(double db){
        if(!Double.isFinite(db)||db< -55)return Band.SILENCE;
        if(db< -35)return Band.WHISPER;
        if(db< -25)return Band.QUIET;
        if(db< -15)return Band.NORMAL;
        return Band.SHOUT;
    }
    public static boolean audible(Band band,double distance){
        return band!=null&&band!=Band.SILENCE&&Double.isFinite(distance)&&distance>=0&&distance<=band.range();
    }
}
