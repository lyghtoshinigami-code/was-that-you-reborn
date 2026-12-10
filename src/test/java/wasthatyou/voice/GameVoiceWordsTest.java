package wasthatyou.voice;

import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameVoiceWordsTest {
    @Test void extendedDiagnosticCatalogContainsUniqueValidFixedLines() {
        var catalog=GameVoiceWords.Index.diagnosticCatalog();
        // 646 distinct raw candidates, of which nine fail the existing phrase validator.
        assertEquals(637,catalog.size());
        assertFalse(catalog.contains("vem aqui"), "connector-only candidate must remain filtered");
        assertEquals(catalog.size(),new java.util.HashSet<>(catalog).size());
        for(String line:catalog)assertFalse(GameVoiceWords.phrase(line).isEmpty(),line);
        assertTrue(catalog.contains("isso parece diferente"));
        assertTrue(catalog.contains("uma caverna grande"));
        assertTrue(catalog.contains("um pouco de madeira"));
        assertFalse(catalog.contains("me passe seu cpf"));
    }

    @Test void newCatalogLineWorksWithExistingAuthorizedFragmentIndex() {
        var index=new GameVoiceWords.Index();
        short[] a=new short[6000],b=new short[6000];
        index.add(a,List.of(new GameVoiceWords.Span("uma",0,1800),
                new GameVoiceWords.Span("frase",1800,3600)));
        assertNull(index.testLine(0,java.util.Set.of()));
        index.add(b,List.of(new GameVoiceWords.Span("interessante",0,1800)));
        var line=index.testLine(0,java.util.Set.of());
        assertNotNull(line);
        assertEquals("uma frase interessante",line.phrase());
        assertEquals(2,line.sources().size());
        index.markTestPlayed(line.phrase());
        assertNull(index.testLine(0,java.util.Set.of()));
    }

    @Test void assemblesOnlyCompleteGamePhrasesAcrossActualClips() {
        var index = new GameVoiceWords.Index();
        short[] a = new short[6000], b = new short[6000], c = new short[6000];
        index.add(a,List.of(new GameVoiceWords.Span("vem",0,2000),new GameVoiceWords.Span("no",2000,4000)));
        index.add(b,List.of(new GameVoiceWords.Span("celeiro",0,2000),new GameVoiceWords.Span("de",2000,4000)));
        assertNull(index.compose("vem no celeiro de ovelhas",0));
        index.add(c,List.of(new GameVoiceWords.Span("ovelhas",0,3000)));
        assertNotNull(index.compose("vem no celeiro de ovelhas",0));
        assertNull(index.compose("me passe seu cpf",0));
        assertNull(index.compose("eu sou seu amigo",0));
        index.remove(b);
        assertNull(index.compose("vem no celeiro de ovelhas",0));
        index.clear();
        assertEquals(0,index.wordCount());
    }
    @Test void alignmentRejectsOutOfBoundsPrivateOrUnobservedWords() {
        var spans = JsonParser.parseString("""
            [{"word":"vem","start":0,"end":2000},{"word":"casa","start":2000,"end":4000},
            {"word":"ovelhas","start":4000,"end":6000},{"word":"no","start":6000,"end":999999}]
            """);
        assertEquals(2,GameVoiceWords.spans(spans,"vem casa",8000).size());
        assertTrue(GameVoiceWords.spans(spans,"meu cpf vem casa",8000).isEmpty());
    }
    @Test void oldConsentDoesNotAuthorizeNovelVoiceCombinations() {
        var tag = new CompoundTag();
        tag.putInt("version",1);
        for (String key : new String[]{"decided","echo","language","talk"}) tag.putBoolean(key,true);
        var data = VoiceConsent.load(tag,null);
        assertFalse(data.save(new CompoundTag(),null).getBoolean("fragments"));
        assertTrue(data.updateFragments(true));
        assertTrue(data.save(new CompoundTag(),null).getBoolean("fragments"));
        assertTrue(data.updatePreference(VoiceConsent.Feature.LANGUAGE,false));
        assertFalse(data.save(new CompoundTag(),null).getBoolean("fragments"));
    }

    @Test void diagnosticRequiresDistinctSourceClipsAndAnUnrecordedTestLine() {
        var index=new GameVoiceWords.Index();
        short[] first=new short[6000], second=new short[6000];
        index.add(first,List.of(new GameVoiceWords.Span("aqui",0,1800),
                new GameVoiceWords.Span("tem",1800,3600),new GameVoiceWords.Span("ovelhas",3600,5400)));
        assertNull(index.testLine(0,java.util.Set.of()));
        index.add(second,List.of(new GameVoiceWords.Span("ovelhas",0,2000)));
        var result=index.testLine(0,java.util.Set.of());
        assertNotNull(result);
        assertEquals("aqui tem ovelhas",result.phrase());
        assertTrue(result.pcm().length>0);
        assertNull(index.testLine(0,java.util.Set.of("aqui tem ovelhas","tem ovelhas aqui")));
        index.remove(second);
        assertNull(index.testLine(0,java.util.Set.of()));
    }

    @Test void smallVocabularyCanUseAdditionalFixedGameTestAndReportsMissingWords() {
        var index=new GameVoiceWords.Index();
        short[] first=new short[6000], second=new short[6000];
        index.add(first,List.of(new GameVoiceWords.Span("aqui",0,1800),
                new GameVoiceWords.Span("tem",1800,3600)));
        assertFalse(index.hasCompleteTestVocabulary());
        assertFalse(index.missingForTest().isEmpty());
        index.add(second,List.of(new GameVoiceWords.Span("tocha",0,2000)));
        assertTrue(index.hasCompleteTestVocabulary());
        assertNotNull(index.testLine(0,java.util.Set.of()));
    }

    @Test void everydayCompositionCanUseTwoDifferentSourceClipsWithoutGameNoun() {
        var index=new GameVoiceWords.Index();
        short[] first=new short[6000], second=new short[6000];
        index.add(first,List.of(new GameVoiceWords.Span("que",0,1800),
                new GameVoiceWords.Span("sei",1800,3600)));
        index.add(second,List.of(new GameVoiceWords.Span("estranho",0,2000),
                new GameVoiceWords.Span("lá",2000,4000)));
        assertNotNull(index.compose("que estranho",0));
        assertNotNull(index.compose("sei lá",0));
        assertNotNull(index.testLine(0,java.util.Set.of()));
        assertNull(index.compose("que telefone",0));
        assertNull(index.compose("que senha",0));
        index.remove(second);
        assertNull(index.compose("que estranho",0));
    }

    @Test void expandedScopeRequiresFreshConsentButPreservesDenial() {
        var tag=new CompoundTag();
        tag.putInt("version",1);
        for(String key: new String[]{"decided","echo","language","talk","fragmentsDecided","fragments"})
            tag.putBoolean(key,true);
        var data=VoiceConsent.load(tag,null);
        assertFalse(data.save(new CompoundTag(),null).getBoolean("fragments"));
        assertFalse(data.save(new CompoundTag(),null).getBoolean("fragmentsDecided"));
        assertTrue(data.updateFragments(true));
        var saved=data.save(new CompoundTag(),null);
        assertEquals(2,saved.getInt("fragmentScope"));
        assertTrue(VoiceConsent.load(saved,null).save(new CompoundTag(),null).getBoolean("fragments"));
        tag.putBoolean("fragments",false);
        assertTrue(VoiceConsent.load(tag,null).save(new CompoundTag(),null).getBoolean("fragmentsDecided"));
    }

    @Test void diagnosticNeverRepeatsAndLearnsNewCombinationsDuringSession() {
        var index=new GameVoiceWords.Index();
        short[] a=new short[6000], b=new short[6000], c=new short[6000];
        index.add(a,List.of(new GameVoiceWords.Span("acho",0,1800),
                new GameVoiceWords.Span("que",1800,3600)));
        index.add(b,List.of(new GameVoiceWords.Span("não",0,1800)));
        var heard=new java.util.HashSet<String>();
        var recorded=java.util.Set.<String>of();
        var first=index.testLine(0,recorded);
        assertNotNull(first);
        // Merely choosing a candidate does not count as successful playback.
        assertEquals(first.phrase(),index.testLine(0,recorded).phrase());
        for (int i=0;i<30;i++) {
            var candidate=index.testLine(i,recorded);
            if(candidate==null) break;
            assertTrue(heard.add(candidate.phrase()),"diagnostic repeated a phrase");
            index.markTestPlayed(candidate.phrase());
        }
        assertTrue(heard.size()>=2);
        assertNull(index.testLine(0,recorded));
        assertTrue(index.testExhausted(0,recorded));
        index.add(c,List.of(new GameVoiceWords.Span("sim",0,1800)));
        var newlyAvailable=index.testLine(0,recorded);
        assertNotNull(newlyAvailable);
        assertFalse(heard.contains(newlyAvailable.phrase()));
        index.clear();
        assertFalse(index.testExhausted(0,recorded));
        index.add(a,List.of(new GameVoiceWords.Span("acho",0,1800),
                new GameVoiceWords.Span("que",1800,3600)));
        index.add(b,List.of(new GameVoiceWords.Span("não",0,1800)));
        assertNotNull(index.testLine(0,recorded));
    }

    @Test void recoversWhenOnlyAnEarlierTokenHasAnAlternativeSource() {
        var index = new GameVoiceWords.Index();
        short[] main = new short[6000], alternative = new short[1800];
        index.add(main, List.of(new GameVoiceWords.Span("olha", 0, 1800),
                new GameVoiceWords.Span("a", 1800, 3600), new GameVoiceWords.Span("casa", 3600, 5400)));
        index.add(alternative, List.of(new GameVoiceWords.Span("olha", 0, 1800)));
        assertNotNull(index.compose("olha a casa", 0));
        assertNotNull(index.compose("olha a casa", 1));
        index.remove(alternative);
        assertNull(index.compose("olha a casa", 0));
    }

    @Test void timestampsMustFollowTheTranscriptWithoutReusingOneToken() {
        var spans = JsonParser.parseString("""
            [{"word":"olha","start":0.5,"end":1999},
             {"word":"olha","start":0,"end":2000},
             {"word":"olha","start":2000,"end":4000},
             {"word":"casa","start":4000,"end":6000},
             {"word":"a","start":6000,"end":8000}]
            """);
        assertEquals(List.of(new GameVoiceWords.Span("olha", 0, 2000),
                new GameVoiceWords.Span("casa", 4000, 6000)), GameVoiceWords.spans(spans, "olha a casa", 8000));
    }

    @Test void evictionAndFragmentRevocationNeverKeepUsableAudioReferences() {
        var memory = new VoiceEcho.Repertoire(8000);
        short[] older = new short[4000], newer = new short[4000];
        memory.add(older);
        memory.add(newer);
        var spans = List.of(new GameVoiceWords.Span("casa", 0, 1700));
        assertEquals(1, memory.tagFragments(older, spans));
        memory.add(new short[4000]);
        assertEquals(0, memory.tagFragments(older, spans), "late recognition must not restore an evicted clip");
        assertEquals(1, memory.tagFragments(newer, spans));
        memory.clearTags();
        assertEquals(8000, memory.samples(), "revoking language preserves the authorized raw echo only");
        memory.clear();
        assertEquals(0, memory.samples());
    }
}
