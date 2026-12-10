package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecognizedEchoTest {
    @Test void recognitionMetadataOnlyReferencesCurrentFifo() {
        var memory = new VoiceEcho.Repertoire(8);
        short[] a = new short[4], b = new short[5], absent = new short[2];
        memory.add(a);
        memory.markRecognized(absent);
        assertEquals(0,memory.recognizedCount());
        memory.markRecognized(a);
        assertSame(a,memory.newestRecognized());
        memory.add(b);
        assertNull(memory.newestRecognized());
        memory.markRecognized(b);
        assertSame(b,memory.newestRecognized());
        memory.clearTags();
        assertNull(memory.newestRecognized());
        assertEquals(0,memory.recognizedCount());
        assertEquals(1,memory.size());
    }
}
