package wasthatyou.voice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RamSpeechArchiveTest {
    @Test void onlyCompleteFixedUtterancesMatch(){
        assertEquals(0,RamSpeechArchive.category("Já voltei!"));
        assertEquals(1,RamSpeechArchive.category("Bom dia."));
        assertEquals(3,RamSpeechArchive.category("Não entendi"));
        assertEquals(-1,RamSpeechArchive.category("eu"));
        assertEquals(-1,RamSpeechArchive.category("já voltei da escola"));
        assertEquals(-1,RamSpeechArchive.category("não, já voltei"));
    }
}
