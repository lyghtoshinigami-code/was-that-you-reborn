package wasthatyou.darkness.events;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.OtherConcealment.*;

class OtherConcealmentTest {
    private static final Sight OPEN = (v, s) -> true;
    private static final Sight WALLED = (v, s) -> false;
    // viewer at origin looking along +z
    private static final Viewer V = new Viewer(0, 1.6, 0, 0, 0, 1);

    @Test void inFrontInOpenGroundIsExposed() {
        assertTrue(exposed(V, new Site(0, 0, 30), OPEN));
    }

    @Test void behindTheViewerFarAwayIsHiddenButCloseIsStillExposed() {
        assertFalse(exposed(V, new Site(0, 0, -30), OPEN));
        // a quick camera flip or third person: close behind is not safe
        assertTrue(exposed(V, new Site(0, 0, -6), OPEN));
    }

    @Test void wallHidesEverything() {
        assertFalse(exposed(V, new Site(0, 0, 8), WALLED));
    }

    @Test void sideAnglesWithinTheWideConeAreExposed() {
        // ~90 degrees to the side at 30 blocks: could be in view after a small turn
        assertTrue(exposed(V, new Site(30, 1.6, 0), OPEN));
    }

    @Test void secondViewerSeesWhatTheFirstDoesNot() {
        var other = new Viewer(0, 1.6, -60, 0, 0, 1);
        var sight = (Sight) (v, s) -> v == other; // only the second one has line of sight
        assertFalse(hiddenFromAll(List.of(V, other), new Site(0, 0, -30), sight));
        assertTrue(hiddenFromAll(List.of(V), new Site(0, 0, -30), sight));
    }

    @Test void openFieldWaitsInsteadOfShowingTheAppearance() {
        var sites = List.of(new Site(0, 0, 20), new Site(5, 0, 25));
        assertEquals(-1, pickHidden(sites, List.of(V), OPEN));
        assertEquals(1, pickHidden(sites, List.of(V), (v, s) -> s.x() < 1));
    }

    @Test void minimumDistanceAppliesToEveryViewer() {
        var far = new Viewer(100, 0, 100, 0, 0, 1);
        assertFalse(farEnough(List.of(V, far), new Site(0, 0, 10), 15));
        assertTrue(farEnough(List.of(V, far), new Site(0, 0, 20), 15));
    }

    @Test void prefersWalkingAndRelocatesOnlyAfterRealSeparation() {
        assertEquals(Move.STAY, proximityMove(30, 0, 99999, true, false));
        assertEquals(Move.WALK, proximityMove(60, 0, 99999, true, false));
        // far, no path, long separation, nobody sees it, cooled down: unseen relocation
        assertEquals(Move.HIDDEN_RELOCATE, proximityMove(120, 1300, 5000, false, false));
        // somebody is looking: never relocate
        assertNotEquals(Move.HIDDEN_RELOCATE, proximityMove(120, 1300, 5000, false, true));
        // relocated a moment ago: no repeated teleporting
        assertNotEquals(Move.HIDDEN_RELOCATE, proximityMove(120, 1300, 100, false, false));
        // moderately far, short separation, no path: wait
        assertEquals(Move.STAY, proximityMove(80, 100, 99999, false, false));
    }

    @Test void gazeReactionIsNeverTheFirstFrame() {
        for (double r = 0; r <= 1.0; r += 0.25) {
            assertTrue(gazeReactionTicks(r, true) >= 10);
            assertTrue(gazeReactionTicks(r, false) >= 30);
        }
        assertTrue(gazeReactionTicks(1, false) > gazeReactionTicks(0, false));
    }
}
