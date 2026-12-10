package wasthatyou.voice;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** No audio, real model, or world startup required. */
class Phase2MemoryAcceptanceTest {
    private static String token(int i){
        return "z"+(char)('a'+i/676)+(char)('a'+i/26%26)+(char)('a'+i%26);
    }
    private static void entry(LanguageLexicon lex,String text){
        lex.restore(new LanguageLexicon.Entry(text,4,Map.of(LanguageLexicon.Purpose.OTHER,4),
            Map.of(LanguageLexicon.Context.IDLE,4)));
    }
    private static SemanticStudy.Hypothesis known(){
        return new SemanticStudy.Hypothesis("pedra",LanguageLexicon.Purpose.OBJECT,4,2,2);
    }

    @Test void hardLimitsAreEnforcedEvenOnSaveRestoration(){
        var lex=new LanguageLexicon();
        for(int i=0;i<LanguageLexicon.LIMIT+50;i++)entry(lex,token(i));
        assertEquals(LanguageLexicon.LIMIT,lex.size());
        var separate=new LanguageLexicon();
        int accepted=0;
        for(int i=0;i<ContextualKnowledge.LIMIT+30;i++){
            String word=token(i),example=word+" caverna";
            entry(separate,word);entry(separate,example);
            if(separate.contextual.restore(separate,new ContextualKnowledge.Key(word,example),known()))accepted++;
        }
        assertEquals(ContextualKnowledge.LIMIT,accepted);
        assertEquals(ContextualKnowledge.LIMIT,separate.contextual.size());
        var perWord=new LanguageLexicon();entry(perWord,"zunel");
        for(int i=0;i<ContextualKnowledge.PER_WORD+2;i++){
            String example="zunel "+token(i);entry(perWord,example);
            assertEquals(i<ContextualKnowledge.PER_WORD,
                perWord.contextual.restore(perWord,new ContextualKnowledge.Key("zunel",example),known()));
        }
    }

    @Test void saveRoundTripAndMalformedContextRows(){
        var memory=new LanguageMemory();var lex=memory.lexicon;
        var key=new ContextualKnowledge.Key("zunel","zunel na caverna");
        for(int i=0;i<4;i++)memory.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
        assertTrue(lex.contextual.restore(lex,key,known()));
        var saved=memory.save(new CompoundTag(),null);
        var rows=saved.getList("contextual",Tag.TAG_COMPOUND);
        var corrupt=new CompoundTag();
        corrupt.putString("word","inexistente");corrupt.putString("example","inexistente caverna");
        corrupt.putString("meaning","pedra");corrupt.putString("purpose","OBJECT");
        corrupt.putInt("observations",100000);corrupt.putInt("agreements",2);corrupt.putInt("revisions",2);
        rows.add(corrupt);
        var loaded=LanguageMemory.load(saved,null);
        assertEquals(1,loaded.lexicon.contextual.size());
        assertEquals(lex.observationClock(),loaded.lexicon.observationClock());
        assertEquals(ContextualKnowledge.Status.ESTABLISHED,loaded.lexicon.contextual.resolve(key.word(),key.example()).status());
        assertTrue(loaded.erase());
        var empty=LanguageMemory.load(loaded.save(new CompoundTag(),null),null);
        assertEquals(0,empty.lexicon.size());assertEquals(0,empty.lexicon.contextual.size());
    }

    @Test void futureVersionRemainsReadOnly(){
        var tag=new CompoundTag();tag.putInt("version",999);
        var memory=LanguageMemory.load(tag,null);
        memory.observe("Achei ferro",LanguageLexicon.Context.MINING);
        assertEquals(0,memory.lexicon.size());assertFalse(memory.erase());
    }

    @Test void invalidSemanticResponsesAreRejected(){
        var invalid=List.of("null","[]","{}", "{\"purpose\":\"INVALID\",\"meaning\":\"pedra\"}",
            "{\"purpose\":\"OBJECT\",\"meaning\":3}", "{\"purpose\":\"OBJECT\",\"meaning\":\"\"}",
            "{\"purpose\":\"OBJECT\",\"meaning\":\"senha\"}", "{\"purpose\":\"OBJECT\",\"meaning\":\"pedra\",\"extra\":true}");
        for(String raw:invalid)assertThrows(RuntimeException.class,()->SemanticStudy.parse(raw),raw);
        assertEquals(LanguageLexicon.Purpose.OTHER,SemanticStudy.parse("{\"purpose\":\"OTHER\",\"meaning\":\"\"}").purpose());
    }
}
