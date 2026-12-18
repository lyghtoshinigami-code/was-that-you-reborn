package wasthatyou.darkness.events;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.events.OtherSceneDirector.*;

class OtherSceneDirectorTest {
    private static Context ctx(long day) {
        return new Context(day, false, false, false, false, false, false, false, false);
    }
    private static Context rich(long day) {
        return new Context(day, false, false, true, true, true, true, true, false);
    }

    @Test void dayOneHasOnlyTraces() {
        var d = new OtherSceneDirector();
        assertEquals(java.util.List.of(Scene.TRACE), d.eligible(rich(1)));
    }

    @Test void dayTwoAddsOnlyABriefGlimpseNoClearSighting() {
        var d = new OtherSceneDirector();
        assertEquals(java.util.List.of(Scene.TRACE, Scene.GLIMPSE), d.eligible(rich(2)));
        assertFalse(clearSightingAllowed(2));
        assertTrue(clearSightingAllowed(3));
    }

    @Test void treePeekFromDayThree() {
        assertTrue(new OtherSceneDirector().eligible(ctx(3)).contains(Scene.TREE_PEEK));
        assertFalse(new OtherSceneDirector().eligible(ctx(2)).contains(Scene.TREE_PEEK));
    }

    @Test void fenceNeedsAFenceAndAnimals() {
        var d = new OtherSceneDirector();
        assertFalse(d.eligible(ctx(5)).contains(Scene.FENCE_WATCH));
        assertTrue(d.eligible(new Context(5, false, false, true, false, false, false, false, false)).contains(Scene.FENCE_WATCH));
        assertFalse(d.eligible(new Context(4, false, false, true, false, false, false, false, false)).contains(Scene.FENCE_WATCH));
    }

    @Test void imitationNeedsARealWitnessedHabit() {
        var d = new OtherSceneDirector();
        assertFalse(d.eligible(ctx(7)).contains(Scene.IMITATION));
        assertTrue(d.eligible(new Context(7, false, false, false, true, false, false, false, false)).contains(Scene.IMITATION));
    }

    @Test void houseEntryNeedsKnownHomeUsableEntranceAndAbsence() {
        var d = new OtherSceneDirector();
        assertFalse(d.eligible(new Context(10, false, false, false, false, true, true, false, false)).contains(Scene.HOUSE_ENTRY));
        assertFalse(d.eligible(new Context(10, false, false, false, false, true, false, true, false)).contains(Scene.HOUSE_ENTRY));
        assertFalse(d.eligible(new Context(9, false, false, false, false, true, true, true, false)).contains(Scene.HOUSE_ENTRY));
        assertTrue(d.eligible(new Context(10, false, false, false, false, true, true, true, false)).contains(Scene.HOUSE_ENTRY));
    }

    @Test void experimentIsOnlyAnExtensionPoint() {
        var d = new OtherSceneDirector();
        assertFalse(d.eligible(rich(30)).contains(Scene.EXPERIMENT));
        assertTrue(d.eligible(new Context(30, false, false, true, true, true, true, true, true)).contains(Scene.EXPERIMENT));
        assertFalse(d.eligible(new Context(11, false, false, true, true, true, true, true, true)).contains(Scene.EXPERIMENT));
    }

    @Test void pursuerSceneDefersWithoutLosingTheOther() {
        var d = new OtherSceneDirector();
        var c = new Context(5, true, false, false, false, false, false, false, false);
        assertInstanceOf(Defer.class, d.next(c, 100_000, 0.1));
        assertInstanceOf(Defer.class, d.next(new Context(5, false, true, false, false, false, false, false, false), 100_000, 0.1));
        assertInstanceOf(Run.class, d.next(ctx(5), 100_000, 0.1));
    }

    @Test void intervalAndNoImmediateRepetition() {
        var d = new OtherSceneDirector();
        var first = (Run) d.next(rich(8), 100_000, 0.0);
        d.started(first.scene(), 100_000);
        assertInstanceOf(Nothing.class, d.next(rich(8), 100_000 + 100, 0.0));
        long later = 100_000 + MIN_INTERVAL_TICKS + 1;
        var seen = new HashSet<Scene>();
        for (double roll = 0; roll < 1; roll += 0.05) {
            var next = d.next(rich(8), later, roll);
            assertInstanceOf(Run.class, next);
            assertNotEquals(first.scene(), ((Run) next).scene());
            seen.add(((Run) next).scene());
        }
        assertTrue(seen.size() > 1);
    }

    @Test void sameSceneHasALongCooldown() {
        var d = new OtherSceneDirector();
        d.started(Scene.TRACE, 0);
        // day 1: TRACE is the only scene and it is cooling down
        assertInstanceOf(Nothing.class, d.next(ctx(1), SAME_SCENE_COOLDOWN_TICKS - 1, 0.5));
        assertInstanceOf(Run.class, d.next(ctx(1), SAME_SCENE_COOLDOWN_TICKS + 1, 0.5));
    }

    @Test void bodyMayExistFromDayTwoButNotBefore() {
        assertFalse(bodyMayMaterialize(1));
        assertTrue(bodyMayMaterialize(2));
    }

    @Test void homeDiscoveryAchievementFiresOncePerPlayer() {
        var d = new OtherSceneDirector();
        var p = UUID.randomUUID();
        assertFalse(d.homeDiscoveryAwarded(p));
        assertTrue(d.discoveredInsideHome(p));
        assertFalse(d.discoveredInsideHome(p));
        assertTrue(d.discoveredInsideHome(UUID.randomUUID()));
    }

    @Test void persistenceKeepsCooldownsAndAchievement() {
        var d = new OtherSceneDirector();
        var p = UUID.randomUUID();
        d.discoveredInsideHome(p);
        d.started(Scene.GLIMPSE, 5000);
        var back = OtherSceneDirector.decode(d.encode() + "nonsense\nrun BOGUS 1\n");
        assertTrue(back.homeDiscoveryAwarded(p));
        assertFalse(back.discoveredInsideHome(p));
        assertInstanceOf(Nothing.class, back.next(ctx(2), 5000 + 100, 0.5));
    }
}
