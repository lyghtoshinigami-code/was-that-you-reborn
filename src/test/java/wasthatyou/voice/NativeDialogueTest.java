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
}
