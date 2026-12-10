package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VoiceMindTest {
    @Test void distinguishesDiscoveryOpinionAndNegation() {
        var lex=new LanguageLexicon();
        assertEquals(VoiceMind.Sense.FIND,VoiceMind.analyze("Achei ferro",lex,null).sense());
        var opinion=VoiceMind.analyze("Acho que tem ferro",lex,null);
        assertEquals(VoiceMind.Sense.OPINION,opinion.sense());
        assertEquals(NativeDialogue.Certainty.TENTATIVE,opinion.understanding().certainty());
        assertNotEquals(LanguageLexicon.Purpose.DISCOVERY,opinion.understanding().purpose());
        var negated=VoiceMind.analyze("Não encontrei ferro",lex,null);
        assertEquals(NativeDialogue.Certainty.NEGATED,negated.understanding().certainty());
        assertNotEquals(LanguageLexicon.Purpose.DISCOVERY,negated.understanding().purpose());
    }
    @Test void resolvesContrastAndContextualReferences() {
        var lex=new LanguageLexicon();
        var a=VoiceMind.analyze("Não achei ferro mas encontrei carvão",lex,null);
        assertEquals("carvão",a.topic().lemma());
        var b=VoiceMind.analyze("Cadê?",lex,a.topic());
        assertEquals(LanguageLexicon.Purpose.QUESTION,b.understanding().purpose());
        assertEquals("carvão",b.topic().lemma());
        var session=new VoiceMind.Session();
        session.respond("Achei uma caverna",lex);
        assertTrue(session.respond("Onde fica?",lex).text().contains("caverna"));
        assertTrue(session.respond("Tchau",lex).ended());
    }
    @Test void agreesWithGenderAndNumberAndDoesNotLearnFromDiagnostic() {
        var lex=new LanguageLexicon();
        var frame=VoiceMind.analyze("Onde estão as cavernas?",lex,null);
        assertEquals("as cavernas",frame.topic().definite());
        assertTrue(VoiceMind.realize(frame).stream().allMatch(s->s.contains("as cavernas")));
        assertEquals("o baú",VoiceMind.analyze("Onde está o baú",lex,null).topic().definite());
        assertFalse(VoiceMind.analyze("Minha senha é exemplo",lex,null).valid());
        assertEquals(0,lex.size());
    }
    @Test void managerPrefersWholeThenCopyThenSilenceAndAvoidsRepetition() {
        var variants=List.of("Ainda não sei.","Não tenho certeza.");
        var echo=ExpressionManager.plan(variants,List.of(),Set.of(),s->s.equals(variants.get(1)),s->true);
        assertEquals(ExpressionManager.Route.VOICE_ECHO,echo.route());
        assertEquals(variants.get(1),echo.realized());
        var copy=ExpressionManager.plan(variants,List.of(variants.get(0)),Set.of(),s->false,s->true);
        assertEquals(ExpressionManager.Route.VOICE_COPY,copy.route());
        assertEquals(variants.get(1),copy.realized());
        var silent=ExpressionManager.plan(variants,List.of(),Set.of(),s->false,s->false);
        assertEquals(ExpressionManager.Route.SILENCE,silent.route());
        assertFalse(silent.intended().isBlank());
        assertEquals("",silent.realized());
        assertEquals(ExpressionManager.Route.SILENCE,
            ExpressionManager.plan(variants,variants,Set.of(),s->true,s->true).route());
    }
}
