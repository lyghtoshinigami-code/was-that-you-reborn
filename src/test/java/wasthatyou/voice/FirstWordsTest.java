package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FirstWordsTest {
    @Test void noContactNoSpeech() {
        assertNull(FirstWords.choose("broken_language", false, true, true));
        assertNull(FirstWords.choose("first_word", false, false, true));
        assertNull(FirstWords.choose("familiar_phrase", false, false, true));
    }
    @Test void contextualVocabularyOnly() {
        assertEquals(FirstWords.Intent.CALL, FirstWords.choose("broken_language", true, true, false));
        assertEquals(FirstWords.Intent.GREETING, FirstWords.choose("broken_language", true, false, false));
        assertNull(FirstWords.choose("first_word", true, false, false));
        assertNull(FirstWords.choose("familiar_phrase", true, false, false));
        assertEquals(FirstWords.Intent.HOME, FirstWords.choose("first_word", true, false, true));
        assertEquals(FirstWords.Intent.QUESTION, FirstWords.choose("familiar_phrase", true, false, true));
        assertNull(FirstWords.choose("unknown", true, true, true));
    }
    @Test void distortionPreservesLengthAndBounds() {
        short[] input = new short[9600];
        java.util.Arrays.fill(input, Short.MAX_VALUE);
        short[] output = FirstWords.distort(input);
        assertEquals(input.length, output.length);
        assertFalse(java.util.Arrays.equals(input, output));
        for (short sample : output) assertTrue(Math.abs((int)sample) <= 22000);
    }

    @Test void discardedServerCallbackCannotBlockOrReleaseTheNextSession() {
        var slot = new FirstWords.SpeechSlot();
        var stale = slot.claim();
        assertTrue(slot.beginDelivery(stale));
        slot.invalidate(false);
        assertEquals(Boolean.FALSE, stale.result.join());
        assertFalse(slot.current(stale));
        var next = slot.claim();
        assertNotNull(next);
        slot.release(stale);
        assertTrue(slot.current(next));
    }

    @Test void closingDuringSynthesisKeepsThePhysicalWorkerSlotUntilItFinishes() {
        var slot = new FirstWords.SpeechSlot();
        var stale = slot.claim();
        slot.invalidate(false);
        assertNull(slot.claim());
        assertFalse(slot.beginDelivery(stale));
        slot.release(stale);
        assertNotNull(slot.claim());
    }

    @Test void revokedLanguageCannotReenterSpeechHistoryFromAnOldJob() {
        var slot = new FirstWords.SpeechSlot();
        var stale = slot.claim();
        slot.remember(stale, "observação");
        assertTrue(slot.beginDelivery(stale));
        slot.invalidate(true);
        var next = slot.claim();
        slot.remember(stale, "stale");
        assertEquals("", slot.previous(next));
    }
}
