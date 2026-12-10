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
        assertEquals(VoiceMind.Sense.UNKNOWN,VoiceMind.analyze("banco",lex,null).sense());
        // Synthetic arbitrary word: no word-specific logic in production.
        var first=new ContextualKnowledge.Key("xirul","xirul na caverna");
        var second=new ContextualKnowledge.Key("xirul","xirul no rio");
        for(int i=0;i<4;i++){
            lex.observe(first.example(),LanguageLexicon.Context.UNDERGROUND);
            lex.observe(second.example(),LanguageLexicon.Context.IDLE);
        }
        var p=LanguageLexicon.Purpose.OBJECT;
        assertTrue(lex.contextual.restore(lex,first,new SemanticStudy.Hypothesis("pedra",p,4,2,2)));
        assertTrue(lex.contextual.restore(lex,second,new SemanticStudy.Hypothesis("água",p,4,2,2)));
        assertEquals("pedra",lex.contextual.resolve("xirul","xirul perto da caverna").meaning());
        assertEquals("água",lex.contextual.resolve("xirul","xirul perto do rio").meaning());
        assertEquals(ContextualKnowledge.Status.AMBIGUOUS,lex.contextual.resolve("xirul","xirul").status());
        assertEquals(ContextualKnowledge.Status.AMBIGUOUS,lex.contextual.resolve("xirul","xirul caverna rio").status());
        assertEquals(VoiceMind.Sense.CONTEXTUAL,VoiceMind.analyze("xirul caverna",lex,null).sense());
        assertEquals("pedra",VoiceMind.analyze("xirul caverna",lex,null).topic().lemma());
        assertNotEquals(ContextualKnowledge.Status.ESTABLISHED,lex.contextual.resolve("xirul","xirul não caverna").status());
        assertTrue(SemanticNetwork.assess(lex,"xirul",VoiceMind.analyze("xirul",lex,null)).ambiguous());
        assertEquals(VoiceMind.Sense.OPINION,VoiceMind.analyze("acho que tem ferro",lex,null).sense());
        assertEquals(VoiceMind.Sense.FIND,VoiceMind.analyze("achei ferro",lex,null).sense());
        lex.clear();
        assertEquals(0,lex.contextual.size());
    }
    @Test void contextualStudyRequiresFreshEvidenceAndPreservesOtherSenses() {
        var lex=new LanguageLexicon();
        var key=new ContextualKnowledge.Key("xirul","xirul na caverna");
        var other=new ContextualKnowledge.Key("xirul","xirul no rio");
        for(int i=0;i<2;i++)lex.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
        var first=new ContextualKnowledge.Candidate(key,2,null);
        var p=LanguageLexicon.Purpose.OBJECT;
        var answer=new SemanticStudy.Answer("pedra",p);
        assertTrue(lex.contextual.apply(lex,first,answer));
        assertFalse(lex.contextual.apply(lex,first,answer));
        assertEquals(ContextualKnowledge.Status.TENTATIVE,lex.contextual.resolve("xirul",key.example()).status());
        for(int i=0;i<2;i++){
            lex.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
            lex.observe(other.example(),LanguageLexicon.Context.IDLE);
        }
        var prior=lex.contextual.forWord("xirul").getFirst().hypothesis();
        assertTrue(lex.contextual.apply(lex,new ContextualKnowledge.Candidate(key,4,prior),answer));
        assertTrue(lex.contextual.apply(lex,new ContextualKnowledge.Candidate(other,2,null),new SemanticStudy.Answer("água",p)));
        assertEquals(ContextualKnowledge.Status.ESTABLISHED,lex.contextual.resolve("xirul",key.example()).status());
        assertEquals(2,lex.contextual.forWord("xirul").size());
    }
    @Test void uncertaintyAndContextReviewsAreNotConfidentFacts() {
        var lex=new LanguageLexicon();
        var key=new ContextualKnowledge.Key("xirul","xirul na caverna");
        for(int i=0;i<2;i++)lex.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
        var p=LanguageLexicon.Purpose.OBJECT;
        assertTrue(lex.contextual.apply(lex,new ContextualKnowledge.Candidate(key,2,null),new SemanticStudy.Answer("pedra",p)));
        for(int i=0;i<2;i++)lex.observe(key.example(),LanguageLexicon.Context.UNDERGROUND);
        assertTrue(SemanticNetwork.inspect(lex,"xirul").reviewDue());
        assertTrue(SemanticNetwork.assess(lex,"xirul caverna",VoiceMind.analyze("xirul caverna",lex,null)).reviewDue());
        assertEquals(NativeDialogue.Certainty.TENTATIVE,VoiceMind.analyze("Não tenho certeza",lex,null).understanding().certainty());
        var prior=lex.contextual.forWord("xirul").getFirst().hypothesis();
        assertTrue(lex.contextual.apply(lex,new ContextualKnowledge.Candidate(key,4,prior),new SemanticStudy.Answer("pedra",p)));
        assertNotEquals(ContextualKnowledge.Status.ESTABLISHED,lex.contextual.resolve("xirul","xirul sem caverna").status());
        assertFalse(SemanticNetwork.inspect(lex,"xirul").reviewDue());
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
