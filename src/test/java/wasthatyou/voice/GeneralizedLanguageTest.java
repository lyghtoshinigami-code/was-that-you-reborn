package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import static org.junit.jupiter.api.Assertions.*;

class GeneralizedLanguageTest {
    @Test void contextualKnowledgeSurvivesSaveAndClearsWithMemory(){
        var memory=new LanguageMemory();var lex=memory.lexicon;
        var key=new ContextualKnowledge.Key("xirul","xirul na caverna");
        for(int i=0;i<4;i++)memory.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
        assertTrue(lex.contextual.restore(lex,key,new SemanticStudy.Hypothesis(
            "pedra",LanguageLexicon.Purpose.OBJECT,4,2,2)));
        var loaded=LanguageMemory.load(memory.save(new CompoundTag(),null),null);
        assertEquals(ContextualKnowledge.Status.ESTABLISHED,
            loaded.lexicon.contextual.resolve("xirul",key.example()).status());
        assertTrue(loaded.erase());
        assertEquals(0,loaded.lexicon.contextual.size());
    }
    @Test void modelProposalsAreTextOnlyAndBounded(){
        var frame=VoiceMind.analyze("Onde está a caverna?",new LanguageLexicon(),null);
        assertNotNull(GeneralizedExpression.parse(
            "{\"phrase\":\"Ainda não sei onde fica a caverna.\",\"goal\":\"QUESTION\"}",frame));
        assertNull(GeneralizedExpression.parse(
            "{\"phrase\":\"Onde está o baú?\",\"goal\":\"QUESTION\"}",frame));
        assertNull(GeneralizedExpression.parse(
            "{\"phrase\":\"Olá.\",\"goal\":\"GREET\"}",frame));
        assertFalse(GeneralizedExpression.verified("{\"valid\":\"true\"}"));
        assertFalse(GeneralizedExpression.verified("{\"valid\":false}"));
        assertTrue(GeneralizedExpression.verified("{\"valid\":true}"));
    }
}
