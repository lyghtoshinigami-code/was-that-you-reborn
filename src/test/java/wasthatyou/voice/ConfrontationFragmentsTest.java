package wasthatyou.voice;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConfrontationFragmentsTest {
    private static final List<String> LINES=VoiceRoles.CONFRONTATION_LINES;

    @Test void everyConfrontationLineCanBeAssembledFromSeparateRecordings(){
        for(String line:LINES){
            var index=new GameVoiceWords.Index();
            for(String word:GameVoiceWords.phrase(line))
                index.add(new short[8000],List.of(new GameVoiceWords.Span(word,0,4000)));
            assertNotNull(index.composeDetailed(line,0),line);
        }
    }
    @Test void newLineIsAssembledFromThreeOtherSentences(){
        var index=new GameVoiceWords.Index();
        for(String said:List.of("mano você viu meu cachorro","esse aqui não é o seu","eu lembro desse lugar")){
            var spans=new ArrayList<GameVoiceWords.Span>();
            for(String word:said.split(" "))
                spans.add(new GameVoiceWords.Span(word,spans.size()*4000,spans.size()*4000+4000));
            index.add(new short[spans.size()*4000],spans);
        }
        assertEquals(List.of(),index.missingWords("Esse é meu lugar."));
        assertEquals(3,index.composeDetailed("Esse é meu lugar.",0).sources().size());
        assertEquals(List.of("voltei"),index.missingWords("Eu voltei."));
    }
    @Test void fragmentOnlyWordsDoNotWidenTheGeneralVocabulary(){
        for(String word:List.of("real","voltei","devia","estar","fiz"))
            assertTrue(GameVoiceWords.word(word).isEmpty(),word);
    }
}
