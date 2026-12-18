package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.OtherSenses.Action.*;
import static wasthatyou.darkness.events.OtherSenses.Evidence.*;

class OtherSensesTest {
    @Test void nothingBehindAWallThatIsSilent() {
        // Placing a torch behind a wall: no line of sight, no sound.
        assertEquals(NONE, OtherSenses.witness(HAND_ITEM, 6, false, false, 0.5));
    }

    @Test void miningThroughAWallIsHeardButTheItemIsNotKnown() {
        var e = OtherSenses.witness(BREAK_BLOCK, 12, false, false, 0.4);
        assertEquals(SOUND, e);
        assertFalse(e.knowsItem());
        assertTrue(e.any());
    }

    @Test void closeAndVisibleGivesDetail() {
        var e = OtherSenses.witness(HAND_ITEM, 10, true, false, 0);
        assertEquals(SIGHT, e);
        assertTrue(e.knowsItem());
    }

    @Test void farAwayOnlyPresenceNotDetail() {
        assertTrue(OtherSenses.seesPresence(40, true));
        assertFalse(OtherSenses.seesDetail(40, true, false));
        assertEquals(NONE, OtherSenses.witness(HAND_ITEM, 40, true, false, 0));
    }

    @Test void darknessShortensDetailRange() {
        assertTrue(OtherSenses.seesDetail(15, true, false));
        assertFalse(OtherSenses.seesDetail(15, true, true));
    }

    @Test void wallsShrinkHearing() {
        assertTrue(OtherSenses.hears(BREAK_BLOCK, 15, 0));
        assertFalse(OtherSenses.hears(BREAK_BLOCK, 15, 0.5));
        assertFalse(OtherSenses.hears(HAND_ITEM, 1, 0));
    }
}
