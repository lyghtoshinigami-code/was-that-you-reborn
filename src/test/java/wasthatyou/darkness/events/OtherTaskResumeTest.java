package wasthatyou.darkness.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.OtherTaskResume.*;

class OtherTaskResumeTest {
    @Test void threatInterruptsAndTheObjectiveResumesAtTheSameStep() {
        var t = new OtherTaskResume();
        t.begin("iron", 4, "mine iron");
        t.interrupt(1000);
        assertFalse(t.active());
        var r = t.resume(1200);
        assertEquals("iron", t.objective());
        assertEquals(4, t.step());
        assertFalse(r.stale());
    }

    @Test void staleResumeStepsBackToReverify() {
        var t = new OtherTaskResume();
        t.begin("iron", 4, "x");
        t.interrupt(0);
        var r = t.resume(STALE_AFTER_TICKS + 1);
        assertTrue(r.stale());
        assertEquals(3, t.step());
        assertEquals("iron", t.objective());
    }

    @Test void nestedInterruptionsResumeInOrderAndAreBounded() {
        var t = new OtherTaskResume();
        for (int i = 0; i < 6; i++) { t.begin("g" + i, i, ""); t.interrupt(i); }
        assertEquals(MAX_DEPTH, t.depth());
        t.resume(10);
        assertEquals("g5", t.objective());
        t.interrupt(11);
        t.resume(12);
        assertEquals("g5", t.objective());
        assertNull(new OtherTaskResume().resume(0));
    }

    private static Observation work(long tick, String action, long sig, double dist, boolean path, boolean tool, boolean mat) {
        return new Observation(tick, Activity.WORKING, action, sig, dist, path, tool, mat);
    }

    @Test void observingRestingAndShortWaitingAreNotStuck() {
        var t = new OtherTaskResume();
        for (long tick = 0; tick < 5000; tick += 20) {
            assertFalse(t.observe(new Observation(tick, Activity.OBSERVING, "watch_player", 0, 10, true, true, true)).stuck());
            assertFalse(t.observe(new Observation(tick, Activity.RESTING, "sleep", 0, 0, true, true, true)).stuck());
        }
        var w = new OtherTaskResume();
        for (long tick = 0; tick < WAIT_LIMIT_TICKS; tick += 20)
            assertFalse(w.observe(new Observation(tick, Activity.WAITING, "furnace", 0, 0, true, true, true)).stuck());
    }

    @Test void waitingForeverBecomesATimeout() {
        var t = new OtherTaskResume();
        Verdict v = Verdict.FINE;
        for (long tick = 0; tick <= WAIT_LIMIT_TICKS + 40 && !v.stuck(); tick += 20)
            v = t.observe(new Observation(tick, Activity.WAITING, "furnace", 0, 0, true, true, true));
        assertTrue(v.stuck());
        assertEquals(Cause.WAIT_TIMEOUT, v.cause());
    }

    @Test void progressKeepsItFromBeingStuck() {
        var t = new OtherTaskResume();
        for (long tick = 0; tick < 4000; tick += 20)
            assertFalse(t.observe(work(tick, "mine", tick / 100, 5, true, true, true)).stuck());
    }

    @Test void sameActionWithoutProgressIsDiagnosedByCause() {
        var t = new OtherTaskResume();
        Verdict v = Verdict.FINE;
        for (long tick = 0; tick < 1000 && !v.stuck(); tick += 20) v = t.observe(work(tick, "mine", 1, 6, true, false, true));
        assertTrue(v.stuck());
        assertEquals(Cause.MISSING_TOOL, v.cause());
        assertEquals(Approach.ACQUIRE_TOOL, v.approach());

        var u = new OtherTaskResume();
        v = Verdict.FINE;
        for (long tick = 0; tick < 1000 && !v.stuck(); tick += 20) v = u.observe(work(tick, "walk", 1, 30, false, true, true));
        assertEquals(Cause.NO_PATH, v.cause());

        var w = new OtherTaskResume();
        v = Verdict.FINE;
        for (long tick = 0; tick < 1000 && !v.stuck(); tick += 20) v = w.observe(work(tick, "walk", 1, 30, true, true, true));
        assertEquals(Cause.TERRAIN_BLOCK, v.cause());
        assertEquals(Approach.DIG_OR_BRIDGE, v.approach());
    }

    @Test void repeatedFailureTriesDifferentApproachesThenAbandonsTemporarilyWithAReason() {
        var t = new OtherTaskResume();
        var approaches = new java.util.ArrayList<Approach>();
        Verdict last = Verdict.FINE;
        long abandonTick = -1;
        for (long tick = 0; tick < 6000 && !last.abandonTemporarily(); tick += 20) {
            var v = t.observe(work(tick, "mine", 1, 6, true, true, true));
            if (v.stuck()) { approaches.add(v.approach()); last = v; abandonTick = tick; }
        }
        assertEquals(3, approaches.size());
        assertEquals(3, new java.util.HashSet<>(approaches).size(), "each attempt must use a new approach: " + approaches);
        assertTrue(last.abandonTemporarily());
        assertTrue(last.reason().contains("abandon_for"));
        assertTrue(t.abandoned(abandonTick + 1));
        assertFalse(t.abandoned(abandonTick + ABANDON_COOLDOWN_TICKS + 1));
        assertFalse(t.log().isEmpty());
        assertTrue(t.log().getLast().contains("cause="));
    }
}
