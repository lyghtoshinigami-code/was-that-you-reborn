package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LearningHowToLearnTest {
    @Test void semanticRelationsAreEvidenceNotFacts() {
        var lex=new LanguageLexicon();
        lex.observe("ferro na caverna",LanguageLexicon.Context.UNDERGROUND);
        lex.observe("ferro na caverna",LanguageLexicon.Context.MINING);
        var concept=SemanticNetwork.inspect(lex,"ferro");
        assertEquals(SemanticNetwork.Knowledge.DICTIONARY,concept.knowledge());
        assertTrue(concept.links().stream().anyMatch(l->l.target().equals("caverna")
                &&l.relation()==SemanticNetwork.Relation.CO_OCCURRENCE&&l.evidence()==2));
        assertEquals(SemanticNetwork.Knowledge.UNKNOWN,SemanticNetwork.inspect(lex,"xirul").knowledge());
        lex.clear();
        assertTrue(SemanticNetwork.inspect(lex,"ferro").links().isEmpty());
    }
    @Test void knownUncertainAndUnknownAreDistinct() {
        var lex=new LanguageLexicon();
        lex.observe("xirul",LanguageLexicon.Context.IDLE);
        assertEquals(SemanticNetwork.Knowledge.OBSERVED,SemanticNetwork.inspect(lex,"xirul").knowledge());
        lex.restoreMeaning("xirul",new SemanticStudy.Hypothesis("pedra",LanguageLexicon.Purpose.OBJECT,1,1,1));
        assertEquals(SemanticNetwork.Knowledge.TENTATIVE,SemanticNetwork.inspect(lex,"xirul").knowledge());
        lex.observe("xirul",LanguageLexicon.Context.MINING);
        lex.observe("xirul",LanguageLexicon.Context.UNDERGROUND);
        assertTrue(SemanticNetwork.inspect(lex,"xirul").reviewDue());
        var frame=VoiceMind.analyze("xirul ferro",lex,null);
        var assessment=SemanticNetwork.assess(lex,"xirul ferro",frame);
        assertEquals(1,assessment.known());
        assertEquals(1,assessment.uncertain());
    }
    @Test void contextualSensesAndAbstention() {
        var lex=new LanguageLexicon();
        String[][] examples={{"banco do rio","RIVER_BANK"},{"sentei no banco","SEAT"},
                {"banco","UNKNOWN"},{"banco do rio e assento","UNKNOWN"},
                {"manga madura","FRUIT"},{"manga da camisa","SLEEVE"},{"manga","UNKNOWN"},
                {"acho que tem ferro","OPINION"},{"achei ferro","FIND"}};
        for(var e:examples)
            assertEquals(VoiceMind.Sense.valueOf(e[1]),VoiceMind.analyze(e[0],lex,null).sense(),e[0]);
        assertTrue(SemanticNetwork.assess(lex,"banco",VoiceMind.analyze("banco",lex,null)).ambiguous());
    }
    @Test void explicitCorrectionChangesSessionTopicWithoutWritingFacts() {
        var lex=new LanguageLexicon();var session=new VoiceMind.Session();
        session.respond("Achei ferro",lex);
        var correction=session.respond("Na verdade era carvão",lex);
        assertTrue(correction.text().contains("carvão"));
        assertEquals(1,session.corrections());
        assertTrue(session.respond("Onde fica?",lex).text().contains("carvão"));
        assertEquals(0,lex.size());
    }
    @Test void generatedVariantsKeepTopicAndRejectUnprovenClaims() {
        var lex=new LanguageLexicon();
        var frame=VoiceMind.analyze("Onde estão as cavernas?",lex,null);
        var options=LanguageGenerator.candidates(frame);
        var valid=LanguageGenerator.validated(frame);
        assertTrue(valid.size()>=6);
        assertTrue(valid.stream().allMatch(s->s.contains("as cavernas")));
        assertFalse(LanguageGenerator.evaluate(frame,"As cavernas estão atrás da casa.",options).accepted());
        assertFalse(LanguageGenerator.evaluate(frame,"Minha senha é exemplo",options).accepted());
    }
}
