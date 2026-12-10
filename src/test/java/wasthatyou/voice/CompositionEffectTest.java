package wasthatyou.voice;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CompositionEffectTest {
    @Test void normalProfilePreservesPreparedSpeechWithAudibleMarker() {
        short[] source=new short[9600];
        Arrays.fill(source,(short)1000);
        short[] result=CompositionEffect.render(source,CompositionEffect.Profile.MARKED);
        assertEquals(0,result.length%960);
        assertArrayEquals(source,Arrays.copyOfRange(result,CompositionEffect.MARKER,result.length));
        assertTrue(CompositionEffect.hasSignal(Arrays.copyOf(result,CompositionEffect.MARKER)));
        assertEquals(1000,source[4800]);
    }
    @Test void glitchChangesOnlyMarkerAndNeverCutsPreparedSpeech() {
        short[] source=new short[9600];Arrays.fill(source,(short)1000);
        short[] original=source.clone();
        short[] result=CompositionEffect.render(source,CompositionEffect.Profile.GLITCH);
        short[] normal=CompositionEffect.render(source,CompositionEffect.Profile.MARKED);
        assertArrayEquals(original,Arrays.copyOfRange(result,CompositionEffect.MARKER,result.length));
        assertArrayEquals(original,source);
        assertFalse(Arrays.equals(Arrays.copyOf(result,CompositionEffect.MARKER),
                Arrays.copyOf(normal,CompositionEffect.MARKER)));
        assertTrue(CompositionEffect.hasSignal(Arrays.copyOf(result,CompositionEffect.MARKER)));
        assertEquals(CompositionEffect.Profile.GLITCH,CompositionEffect.choose(0));
        for(int i=1;i<5;i++)assertEquals(CompositionEffect.Profile.MARKED,CompositionEffect.choose(i));
    }
    @Test void silentInputCanBeRejectedAndShortInputRemainsBounded() {
        assertFalse(CompositionEffect.hasSignal(new short[960]));
        assertFalse(CompositionEffect.hasSignal(null));
        assertTrue(CompositionEffect.hasSignal(new short[]{0,1}));
        assertEquals(CompositionEffect.MARKER+960,
                CompositionEffect.render(new short[]{100},CompositionEffect.Profile.GLITCH).length);
        assertTrue(CompositionEffect.render(new short[VoiceEcho.MAX_SAMPLES+1],
                CompositionEffect.Profile.MARKED).length<=480000);
    }
}
