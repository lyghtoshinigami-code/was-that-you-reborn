package wasthatyou.voice;

import java.util.Locale;

/** Meter the final labeled playback. Never store PCM or select speech fragments. */
final class PlaybackLevel {
    private PlaybackLevel() {}
    record Reading(int peak,double rms,int clipped) {
        String summary() {
            return String.format(Locale.ROOT,"peak=%d | rms=%.0f | clipped=%d",peak,rms,clipped);
        }
    }
    static Reading measure(short[] pcm) {
        int peak=0,clipped=0;
        double squares=0;
        for(short sample:pcm) {
            int abs=Math.abs((int)sample);
            peak=Math.max(peak,abs);
            squares+=(double)sample*sample;
            if(abs>=32767)clipped++;
        }
        return new Reading(peak,pcm.length==0?0:Math.sqrt(squares/pcm.length),clipped);
    }
    static Reading limit(short[] pcm,int ceiling) {
        var before=measure(pcm);
        if(ceiling<1||ceiling>32767)throw new IllegalArgumentException("ceiling");
        if(before.peak()<=ceiling)return before;
        double gain=ceiling/(double)before.peak();
        for(int i=0;i<pcm.length;i++)pcm[i]=(short)Math.round(pcm[i]*gain);
        return measure(pcm);
    }
}
