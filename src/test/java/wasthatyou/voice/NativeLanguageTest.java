package wasthatyou.voice;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeLanguageTest {
    @Test void dictionaryResolvesInflectionsWithoutModel() {
        assertTrue(NativeDictionary.lemmas() >= 200);
        assertTrue(NativeDictionary.size() >= 500);
        assertEquals("caverna",NativeDictionary.lookup("CAVERNAS").lemma());
        assertEquals("entender",NativeDictionary.lookup("entendi").lemma());
        assertEquals(NativeDictionary.Part.ADVERB,NativeDictionary.lookup("aqui").part());
        assertNull(NativeDictionary.lookup("zarguito"));
    }
    @Test void nounAgreementAndNativeVariation() {
        assertEquals("esta região",NativeGrammar.nounPhrase("região"));
        assertEquals("este lugar",NativeGrammar.nounPhrase("lugar"));
        var rng = new Random(42);
        var seen = new HashSet<String>();
        String previous = "";
        for (int i=0;i<100;i++) {
            String line = NativeGrammar.compose(NativeGrammar.Intent.UNDERSTAND,false,previous,Set.of("lugar"),rng);
            assertNotEquals(previous,line);
            assertTrue(line.endsWith("."));
            assertFalse(line.contains("esta lugar"));
            seen.add(line);
            previous = line;
        }
        assertTrue(seen.size() > 10);
    }
    @Test void observedDictionaryWordsNeedNoModelStudy() {
        var lex = new LanguageLexicon();
        lex.observe("caverna",LanguageLexicon.Context.IDLE);
        assertEquals(1,lex.dictionaryKnown());
        assertEquals(0,lex.studied());
        assertTrue(lex.nextStudy().isEmpty());
        lex.observe("zarguito",LanguageLexicon.Context.IDLE);
        assertEquals("zarguito",lex.nextStudy().orElseThrow().entry().expression());
    }
}
