package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeFragmentTest {
    private static void add(GameVoiceWords.Index index, String word) {
        short[] clip = new short[3200];
        Arrays.fill(clip,(short)1000);
        assertEquals(1,index.add(clip,List.of(new GameVoiceWords.Span(word,0,3200))));
    }
    @Test void nativeLineRequiresCompleteAuthorizedVocabularyAndDistinctClips() {
        var index = new GameVoiceWords.Index();
        add(index,"quero");
        assertNull(index.nativeLine(NativeGrammar.Intent.UNDERSTAND,false,0,Set.of()));
        add(index,"entender");
        var line = index.nativeLine(NativeGrammar.Intent.UNDERSTAND,false,0,Set.of());
        assertNotNull(line);
        assertEquals("quero entender",line.phrase());
        assertEquals(2,line.sources().size());
        assertNull(index.nativeLine(NativeGrammar.Intent.UNDERSTAND,false,0,Set.of(line.phrase())));
        index.markNativePlayed(line);
        assertNull(index.nativeLine(NativeGrammar.Intent.UNDERSTAND,false,0,Set.of()));
        index.clear();
        assertEquals(0,index.nativeCoverage(NativeGrammar.Intent.UNDERSTAND,false));
    }
    @Test void nativeFramesDoNotAcceptExternalText() {
        var index = new GameVoiceWords.Index();
        for (String word : List.of("quero","entender","este","lugar")) add(index,word);
        assertNull(index.nativeLine(NativeGrammar.Intent.EXPLORE,false,0,Set.of()));
    }
}
