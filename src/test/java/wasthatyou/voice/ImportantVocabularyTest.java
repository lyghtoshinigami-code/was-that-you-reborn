package wasthatyou.voice;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImportantVocabularyTest {
    @Test void repeatedKnownExpressionsSurviveExpiryAndWorldRoundTrip() {
        var memory=new LanguageMemory();
        for(int i=0;i<3;i++){
            memory.observe("vem aqui",LanguageLexicon.Context.IDLE);
            memory.observe("não",LanguageLexicon.Context.MOVING);
            memory.observe("caverna",LanguageLexicon.Context.UNDERGROUND);
            memory.observe("zarguito",LanguageLexicon.Context.IDLE);
        }
        for(int i=0;i<300;i++)memory.observe("madeira",LanguageLexicon.Context.IDLE);
        var restored=LanguageMemory.load(memory.save(new CompoundTag(),null),null);
        var groups=restored.lexicon.importantVocabulary();
        assertTrue(groups.get(ImportantVocabulary.Section.CONTACT).stream().anyMatch(e->e.expression().equals("vem aqui")));
        assertTrue(groups.get(ImportantVocabulary.Section.RESPONSE).stream().anyMatch(e->e.expression().equals("não")));
        assertTrue(groups.get(ImportantVocabulary.Section.ENVIRONMENT).stream().anyMatch(e->e.expression().equals("caverna")));
        assertFalse(restored.lexicon.entries().stream().anyMatch(e->e.expression().equals("zarguito")));
        assertTrue(restored.erase());
        assertTrue(restored.lexicon.importantVocabulary().isEmpty());
    }
    @Test void knownPriorityIsRetainedOnFirstObservationButUnknownTextIsNotPromoted() {
        var lex=new LanguageLexicon();
        lex.observe("vem aqui",LanguageLexicon.Context.IDLE);
        for(int i=0;i<20;i++)lex.observe("zarguito",LanguageLexicon.Context.IDLE);
        assertTrue(lex.importantVocabulary().get(ImportantVocabulary.Section.CONTACT).stream()
                .anyMatch(e->e.expression().equals("vem aqui")&&e.count()==1));
        assertFalse(lex.importantVocabulary().values().stream().flatMap(java.util.Collection::stream)
                .anyMatch(e->e.expression().equals("zarguito")));
        assertNull(ImportantVocabulary.section("senha"));
        assertNull(ImportantVocabulary.section("zarguito"));
    }
    @Test void singleOrdinaryObservationExpiresButRepeatedAndPriorityWordsRemain() {
        var lex=new LanguageLexicon();
        lex.observe("casa",LanguageLexicon.Context.IDLE);
        lex.observe("vem aqui",LanguageLexicon.Context.IDLE);
        lex.observe("caverna",LanguageLexicon.Context.IDLE);
        lex.observe("caverna",LanguageLexicon.Context.IDLE);
        for(int i=0;i<260;i++)lex.observe("madeira",LanguageLexicon.Context.IDLE);
        assertNull(lex.entry("casa"));
        assertNotNull(lex.entry("vem aqui"));
        assertNotNull(lex.entry("caverna"));
    }
    @Test void sectionCapacityIsBounded() {
        var lex=new LanguageLexicon();
        for(String item:new String[]{"lugar","ambiente","região","mundo","espaço","local","caverna","gruta","túnel","passagem","caminho","trilha","entrada","saída","casa","quarto"}) {
            for(int i=0;i<3;i++)lex.observe(item,LanguageLexicon.Context.IDLE);
        }
        assertEquals(ImportantVocabulary.PER_SECTION,lex.importantVocabulary().get(ImportantVocabulary.Section.ENVIRONMENT).size());
    }
}
