package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SemanticReliabilityTest {
    @Test void independentAgreementRequiresSameMeaningAsWellAsPurpose() {
        var entry = new LanguageLexicon.Entry("zarguito",4,Map.of(),Map.of());
        var first = SemanticStudy.revise(new SemanticStudy.Candidate(entry,null,List.of()),
                new SemanticStudy.Answer("objeto de madeira",LanguageLexicon.Purpose.OBJECT));
        var changed = SemanticStudy.revise(new SemanticStudy.Candidate(entry,first,List.of()),
                new SemanticStudy.Answer("objeto de pedra",LanguageLexicon.Purpose.OBJECT));
        assertEquals(1,changed.agreements());
        assertFalse(changed.usable());
        var agreed = SemanticStudy.revise(new SemanticStudy.Candidate(entry,changed,List.of()),
                new SemanticStudy.Answer("Objeto de pedra.",LanguageLexicon.Purpose.OBJECT));
        assertTrue(agreed.usable());
    }
    @Test void meaningCanBeConsistentWithoutKnownIntent() {
        var entry = new LanguageLexicon.Entry("zarguito",4,Map.of(),Map.of());
        var answer = new SemanticStudy.Answer("expressão informal",LanguageLexicon.Purpose.OTHER);
        var first = SemanticStudy.revise(new SemanticStudy.Candidate(entry,null,List.of()),answer);
        var second = SemanticStudy.revise(new SemanticStudy.Candidate(entry,first,List.of()),answer);
        assertTrue(second.meaningUsable());
        assertFalse(second.usable());
        assertFalse(new SemanticStudy.Candidate(entry,first,List.of()).evidence().contains("previous_hypothesis"));
    }
    @Test void consistentMeaningsWithoutAnIntentRemainEligibleForRetention() {
        var lex = new LanguageLexicon();
        for (int i=0;i<4;i++) lex.observe("zarguito",LanguageLexicon.Context.IDLE);
        var hypothesis = new SemanticStudy.Hypothesis("expressão informal",LanguageLexicon.Purpose.OTHER,4,2,2);
        lex.restoreMeaning("zarguito",hypothesis);
        assertEquals(1,lex.establishedMeanings());
        assertEquals(0,lex.establishedPurposes());
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION,lex.purposeFor("Não sei onde fica a vila"));
        assertEquals(LanguageLexicon.Purpose.REFUSAL,lex.purposeFor("Não quero pegar madeira"));
    }
    @Test void lexicalEvidenceDoesNotInheritUtteranceIntent() {
        var lex = new LanguageLexicon();
        lex.observe("Nossa!",LanguageLexicon.Context.IDLE);
        assertEquals(LanguageLexicon.Purpose.OTHER,lex.entries().getFirst().bestPurpose());
        assertEquals(LanguageLexicon.Purpose.SURPRISE,lex.purposeFor("Nossa!"));
        assertEquals(LanguageLexicon.Purpose.QUESTION,lex.purposeFor("Achei uma vila?"));
        assertEquals(LanguageLexicon.Purpose.REFUSAL,lex.purposeFor("Não quero"));
        assertEquals(LanguageLexicon.Purpose.AGREEMENT,lex.purposeFor("Sim"));
    }
}
