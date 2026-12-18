package wasthatyou.darkness.events;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.OtherHabitLedger.Stage.*;

class OtherHabitLedgerTest {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test void witnessedIsNotTried() {
        var l = new OtherHabitLedger();
        l.witness(A, "offhand:torch", "cave_entrance", 1);
        assertEquals(WITNESSED, l.stage(A, "offhand:torch", "cave_entrance"));
        assertEquals(0.0, OtherHabitLedger.chance(l.get(A, "offhand:torch", "cave_entrance")));
        assertFalse(l.shouldExperiment(A, "offhand:torch", "cave_entrance", 0.0));
    }

    @Test void repetitionRaisesCuriosityThenTriesThenAdopts() {
        var l = new OtherHabitLedger();
        for (int i = 0; i < 2; i++) l.witness(A, "offhand:torch", "cave_entrance", 1 + i);
        assertEquals(CURIOUS, l.stage(A, "offhand:torch", "cave_entrance"));
        double curious = OtherHabitLedger.chance(l.get(A, "offhand:torch", "cave_entrance"));
        assertTrue(curious > 0);
        l.witness(A, "offhand:torch", "cave_entrance", 3);
        assertTrue(OtherHabitLedger.chance(l.get(A, "offhand:torch", "cave_entrance")) > curious);

        l.attempted(A, "offhand:torch", "cave_entrance", false, 4);
        assertEquals(TRIED, l.stage(A, "offhand:torch", "cave_entrance"));
        l.attempted(A, "offhand:torch", "cave_entrance", true, 5);
        assertEquals(CONFIRMED, l.stage(A, "offhand:torch", "cave_entrance"));
        l.attempted(A, "offhand:torch", "cave_entrance", true, 6);
        l.attempted(A, "offhand:torch", "cave_entrance", true, 7);
        assertEquals(ADOPTED, l.stage(A, "offhand:torch", "cave_entrance"));
        assertEquals(0.9, OtherHabitLedger.chance(l.get(A, "offhand:torch", "cave_entrance")));
    }

    @Test void cannotTryWhatWasNeverSeen() {
        var l = new OtherHabitLedger();
        l.attempted(A, "offhand:torch", "cave_entrance", true, 1);
        assertEquals(0, l.size());
    }

    @Test void multiplayerAttributionNamesTheMainTeacher() {
        var l = new OtherHabitLedger();
        l.witness(A, "close_door", "leaving", 1);
        for (int i = 0; i < 3; i++) l.witness(B, "close_door", "leaving", 2);
        assertEquals(B, l.teacher("close_door", "leaving"));
        assertEquals(1, l.get(A, "close_door", "leaving").seen());
    }

    @Test void candidatesAreContextBoundAndOrdered() {
        var l = new OtherHabitLedger();
        for (int i = 0; i < 4; i++) l.witness(A, "offhand:torch", "dark", i);
        for (int i = 0; i < 2; i++) l.witness(A, "axe:log", "forest", i);
        var dark = l.candidates("dark");
        assertEquals(1, dark.size());
        assertEquals("offhand:torch", dark.getFirst().key().kind());
        assertTrue(l.candidates("nowhere").isEmpty());
    }

    @Test void persistenceRoundTripKeepsEverythingAndSkipsDamagedLines() {
        var l = new OtherHabitLedger();
        for (int i = 0; i < 3; i++) l.witness(A, "offhand:torch", "dark", i + 1);
        l.attempted(A, "offhand:torch", "dark", true, 9);
        var text = l.encode() + "garbage line\n" + "x\ty\tz\n";
        var back = OtherHabitLedger.decode(text);
        assertEquals(1, back.size());
        var h = back.get(A, "offhand:torch", "dark");
        assertEquals(3, h.seen());
        assertEquals(1, h.tried());
        assertEquals(1, h.worked());
        assertEquals(CONFIRMED, h.stage());
        assertEquals(1, h.firstDay());
        assertEquals(9, h.lastDay());
    }

    @Test void inputsAreSanitisedAndBounded() {
        var l = new OtherHabitLedger();
        l.witness(A, "a\tb\nc", null, 1);
        var back = OtherHabitLedger.decode(l.encode());
        assertEquals(1, back.size());
        for (int i = 0; i < OtherHabitLedger.LIMIT + 50; i++) l.witness(A, "k" + i, "c", 1);
        assertEquals(OtherHabitLedger.LIMIT, l.size());
        assertNotNull(OtherHabitLedger.decode(null));
    }
}
