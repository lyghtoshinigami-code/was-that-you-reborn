package wasthatyou.darkness;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import wasthatyou.darkness.events.DeadSilenceHearing;
class DeadSilenceHearingTest {
    @Test void oldNoiseCannotSupportAStrike(){
        assertTrue(DeadSilenceHearing.freshForStrike(0));
        assertTrue(DeadSilenceHearing.freshForStrike(50));
        assertFalse(DeadSilenceHearing.freshForStrike(51));
        assertFalse(DeadSilenceHearing.freshForStrike(-1));
    }
    @Test void thresholdsAndRange(){
        assertEquals(0,DeadSilenceHearing.priority(24,1));
        assertTrue(DeadSilenceHearing.priority(35,20)>0);
        assertEquals(0,DeadSilenceHearing.priority(100,50.01));
        assertEquals(50,DeadSilenceHearing.range(100));
    }
    @Test void louderOrMoreRecentNoiseCanReplaceTarget(){
        assertFalse(DeadSilenceHearing.switchSource(50,0,40));
        assertTrue(DeadSilenceHearing.switchSource(50,0,60));
        assertTrue(DeadSilenceHearing.switchSource(50,60,20));
    }
    @Test void entitySoundsAndSteps(){
        assertEquals(70,DeadSilenceHearing.emittedSoundScore(1));
        assertEquals(35,DeadSilenceHearing.gameScore("step",false));
        assertEquals(90,DeadSilenceHearing.gameScore("explode",false));
    }
}
