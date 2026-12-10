package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FictionalAudioTestTest {
    @Test void acceptsNovelShortPortugueseText(){
        assertEquals(List.of("hoje","quero","conhecer","outro","lugar"),
                FictionalAudioTest.words("Hoje quero conhecer outro lugar."));
        assertTrue(FictionalAudioTest.words("um dois três quatro cinco seis sete oito nove").isEmpty());
        assertTrue(FictionalAudioTest.words("senha").isEmpty());
        assertTrue(FictionalAudioTest.words("").isEmpty());
    }
    @Test void syntheticPartsKeepOrderAndFrameAlignment(){
        short[] first={11,22,33},second={44,55,66};
        var result=FictionalAudioTest.join(List.of(first,second));
        assertEquals(0,result.length%960);
        assertArrayEquals(first,Arrays.copyOfRange(result,0,3));
        assertArrayEquals(second,Arrays.copyOfRange(result,963,966));
        assertEquals(0,result[3]);assertEquals(0,result[962]);
    }
    @Test void missingAndOversizedPartsDoNotProduceAudio(){
        assertEquals(0,FictionalAudioTest.join(List.of()).length);
        assertEquals(0,FictionalAudioTest.join(List.of(new short[0])).length);
        assertEquals(0,FictionalAudioTest.join(List.of(new short[FictionalAudioTest.MAX_SAMPLES],new short[960])).length);
    }
}
