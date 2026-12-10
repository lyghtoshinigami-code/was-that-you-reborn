package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeDialogueTest {
    @Test void knownIntentsHaveBoundedResponsesWithoutInventedFacts() {
        var lex = new LanguageLexicon();
        assertEquals("Olá.",NativeDialogue.reply(lex.purposeFor("Oi")));
        assertEquals("Tudo bem.",NativeDialogue.reply(lex.purposeFor("Não quero")));
        assertEquals("Ainda não sei responder a essa pergunta.",NativeDialogue.reply(lex.purposeFor("Onde está a vila?")));
        for (var p : LanguageLexicon.Purpose.values())
            assertFalse(NativeDialogue.reply(p).isBlank());
    }
    @Test void shortDialogueRemembersGameTopicAndEndsAfterThreeTurns() {
        var lex = new LanguageLexicon();
        var session = new NativeDialogue.Session();
        var first = session.respond("Achei uma caverna",lex);
        assertEquals("caverna",first.input().topic());
        assertFalse(first.ended());
        var second = session.respond("Onde fica?",lex);
        assertTrue(second.text().contains("caverna"));
        assertFalse(second.ended());
        assertTrue(session.respond("Sim",lex).ended());
        assertTrue(session.respond("Oi",lex).ended());
        assertEquals(3,session.turns());
    }
    @Test void implicitQuestionsAndUncertainReportsAreNotDiscoveries() {
        var lex = new LanguageLexicon();
        assertEquals(LanguageLexicon.Purpose.QUESTION,NativeDialogue.understand("Onde fica a vila",lex).purpose());
        var uncertain = NativeDialogue.understand("Talvez eu tenha encontrado uma caverna",lex);
        assertEquals(NativeDialogue.Certainty.TENTATIVE,uncertain.certainty());
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION,uncertain.purpose());
        var negated = NativeDialogue.understand("Não achei madeira",lex);
        assertEquals(NativeDialogue.Certainty.NEGATED,negated.certainty());
        assertEquals(LanguageLexicon.Purpose.DESCRIPTION,negated.purpose());
        var contrast = NativeDialogue.understand("Não achei ferro mas encontrei carvão",lex);
        assertEquals("carvão",contrast.topic());
        assertEquals(NativeDialogue.Certainty.ASSERTED,contrast.certainty());
        assertEquals(LanguageLexicon.Purpose.DISCOVERY,contrast.purpose());
    }
    @Test void noPersonalTopicAndRefusalEndsDialogue() {
        var lex = new LanguageLexicon();
        var session = new NativeDialogue.Session();
        assertTrue(session.respond("Não quero",lex).ended());
        assertEquals("",NativeDialogue.understand("Meu nome é Exemplo",lex).topic());
        assertTrue(NativeDialogue.understand("Não achei madeira",lex).negative());
    }
}
