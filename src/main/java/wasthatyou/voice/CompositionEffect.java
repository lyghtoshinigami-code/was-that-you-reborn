package wasthatyou.voice;

/** Audible fictional marker and occasional intentional malfunction.
 * Operates on already prepared PCM; never changes segmentation, alignment or voice identity.
 * All compositions retain an audible electronic marker. The explicit private
 * diagnostic can omit the legacy tremolo and echo while keeping this marker. */
final class CompositionEffect {
    enum Profile { MARKED, GLITCH }
    static final int FRAME = 960;
    static final int MARKER = 4 * FRAME;
    static Profile choose(int roll) { return roll == 0 ? Profile.GLITCH : Profile.MARKED; }

    static boolean hasSignal(short[] samples) {
        if(samples == null || samples.length == 0) return false;
        for(short s : samples) if(s != 0) return true;
        return false;
    }

    static short[] render(short[] prepared, Profile profile) {
        // 48 kHz mono, preserve frame alignment; input is never mutated.
        int n = Math.min(prepared.length, VoiceEcho.MAX_SAMPLES);
        int padded = ((n + FRAME - 1) / FRAME) * FRAME;
        short[] result = new short[MARKER + padded];
        System.arraycopy(prepared,0,result,MARKER,n);
        // Two short, unmistakably electronic tones, with a quiet gap before speech.
        tone(result,0,FRAME,720);
        // In the glitch profile only the electronic identifier stutters.
        // Do not deliberately interrupt a phoneme or erase speech samples.
        if(profile == Profile.GLITCH) {
            tone(result,FRAME,FRAME/3,1080);
            tone(result,FRAME+2*FRAME/3,FRAME/3,540);
        } else {
            tone(result,FRAME,FRAME,1080);
        }
        return result;
    }
    private static void tone(short[] output,int offset,int length,int hz) {
        for(int i=0;i<length;i++) {
            double envelope=Math.sin(Math.PI*i/(length-1));
            output[offset+i]=(short)(2500*envelope*Math.sin(2*Math.PI*hz*i/48000.0));
        }
    }
}
