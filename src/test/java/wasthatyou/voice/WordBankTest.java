package wasthatyou.voice;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WordBankTest {
    private static List<GameVoiceWords.Span> spans(String... words){
        var result=new ArrayList<GameVoiceWords.Span>();
        for(String word:words)result.add(new GameVoiceWords.Span(word,result.size()*4000,result.size()*4000+4000));
        return result;
    }
    @Test void wordsSurviveANewSessionAndFormALine() throws IOException {
        var dir=Files.createTempDirectory("wty").resolve("player");
        var first=new WordBank(dir);
        first.enable();
        assertEquals(3,first.remember(new short[12000],spans("esse","aqui","é")));
        assertEquals(2,first.remember(new short[8000],spans("meu","cachorro")));
        assertEquals(1,first.remember(new short[4000],spans("lugar")));
        var later=new WordBank(dir);
        assertTrue(later.words().containsAll(List.of("é","cachorro","lugar")));
        var index=later.indexFor(GameVoiceWords.phrase("Esse é meu lugar."));
        assertNotNull(index.composeDetailed("Esse é meu lugar.",0));
    }
    @Test void multiplayerConsentIsSeparateAndErasedWithTheWords() throws IOException {
        var bank=new WordBank(Files.createTempDirectory("wty").resolve("player"));
        bank.enable();
        assertFalse(bank.coopMember());
        bank.coopJoin();
        assertTrue(bank.coopMember());
        bank.erase();
        assertFalse(bank.coopMember());
    }
    @Test void anySentenceOfSavedWordsCanBeSaid() throws IOException {
        var dir=Files.createTempDirectory("wty").resolve("player");
        var bank=new WordBank(dir);
        bank.enable();
        bank.remember(new short[12000],spans("viu","meu","cachorro"));
        var index=bank.indexFor(GameVoiceWords.freeWords("Viu meu cachorro?"));
        assertNotNull(index.composeFree("Viu meu cachorro?",0));
        assertNull(index.composeFree("viu meu gato",0));
        assertTrue(GameVoiceWords.freeWords("senha 1234").isEmpty());
    }
    @Test void nothingIsSavedWithoutOptInAndEraseRemovesEverything() throws IOException {
        var dir=Files.createTempDirectory("wty").resolve("player");
        var bank=new WordBank(dir);
        assertEquals(0,bank.remember(new short[4000],spans("casa")));
        assertFalse(Files.exists(dir));
        bank.enable();
        bank.remember(new short[4000],spans("casa"));
        bank.erase();
        assertFalse(Files.exists(dir));
        assertTrue(bank.words().isEmpty());
    }
    @Test void keepsOnlyAFewRecordingsOfEachWord() throws IOException {
        var dir=Files.createTempDirectory("wty").resolve("player");
        var bank=new WordBank(dir);
        bank.enable();
        for(int i=0;i<8;i++)bank.remember(new short[4000],spans("casa"));
        try(var files=Files.list(dir)){assertEquals((long)WordBank.SAMPLES_PER_WORD,files.count());}
    }
}
