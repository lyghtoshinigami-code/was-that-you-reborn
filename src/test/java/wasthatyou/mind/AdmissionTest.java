package wasthatyou.mind;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.FutureTask;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.perception.Observation.Source;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;

class AdmissionTest {
    @Test void strictOriginAndMode() {
        assertThrows(NullPointerException.class, () -> observation(null, 1, 0, 1));
        assertThrows(NullPointerException.class, () -> new Origin(CONTEXT, null));
        var blind = new Context(SCOPE, CONTEXT.dimension(), 4, Mode.DEAD_SILENCE);
        assertThrows(IllegalArgumentException.class, () -> new Origin(blind, Source.PURSUER_SIGHT));
        var acoustic = new Origin(blind, Source.SILENCE_SOUND);
        assertThrows(IllegalArgumentException.class, () -> observation(acoustic, 1, 0, 121));
        assertThrows(IllegalArgumentException.class, () -> observation(SOUND, 1, 0, 401));
        try (var mind = new MindSession(SCOPE, () -> 2, Set.of(SOUND), true)) {
            assertThrows(IllegalArgumentException.class, () -> mind.input(acoustic));
            assertEquals(Code.WRONG_SCOPE, mind.input(SOUND).apply(observation(acoustic, 1, 0, 120)));
            assertTrue(mind.drain().isEmpty());
        }
    }

    @Test void localIdentityDoesNotGrantCrossSessionOrCrossDimensionAccess() {
        var otherSave = session(2, 7, 4);
        var reopened = session(1, 8, 4);
        assertEquals(SCOPE.identity(), reopened.identity());
        var first = new MindSession(SCOPE, () -> 1201, Set.of(SOUND), true);
        var oldInput = first.input(SOUND);
        oldInput.apply(observation(SOUND, 1, 1200, 1600));
        var evidence = first.drain().getFirst();
        assertEquals(Evidence.Confidence.DIRECT, evidence.confidence());
        assertTrue(evidence.permits(CONTEXT, Purpose.INVESTIGATE, 1599));
        assertFalse(evidence.permits(CONTEXT, Purpose.INVESTIGATE, 1600));
        assertFalse(evidence.permits(CONTEXT, Purpose.INVESTIGATE, 1200));
        assertFalse(evidence.permits(CONTEXT, Purpose.OBSERVE, 1201));
        for (var foreign : Set.of(
                new Context(otherSave, CONTEXT.dimension(), 3, Mode.ORDINARY),
                new Context(reopened, CONTEXT.dimension(), 3, Mode.ORDINARY),
                new Context(session(1, 7, 5), CONTEXT.dimension(), 3, Mode.ORDINARY),
                new Context(SCOPE, "minecraft:the_nether", 3, Mode.ORDINARY),
                new Context(SCOPE, CONTEXT.dimension(), 4, Mode.ORDINARY))) {
            assertFalse(evidence.permits(foreign, Purpose.INVESTIGATE, 1201));
            var origin = new Origin(foreign, Source.PURSUER_SOUND);
            assertEquals(Code.WRONG_SCOPE, oldInput.apply(observation(origin, 2, 1200, 1600)));
            assertEquals(1, admit(origin).id());
        }
        assertThrows(IllegalArgumentException.class, () -> new MindSession(otherSave, () -> 1, Set.of(SOUND), true));
        first.close();
        assertThrows(IllegalStateException.class, () -> oldInput.apply(observation(SOUND, 2, 1200, 1600)));
        assertThrows(IllegalStateException.class, first::drain);
        assertTrue(first.diagnostics().counts().isEmpty());
    }

    @Test void onlyTheOwningThreadCanPublishOrClose() throws Exception {
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(SOUND), true)) {
            var sensor = new Sensor(mind, SOUND);
            var checks = new FutureTask<Void>(() -> {
                assertThrows(IllegalStateException.class, () -> sensor.emit(1, 1, 5));
                assertThrows(IllegalStateException.class, mind::drain);
                assertThrows(IllegalStateException.class, () -> mind.tools().registerSimulation(new Probe()));
                assertThrows(IllegalStateException.class, mind::close);
                return null;
            });
            Thread.startVirtualThread(checks);
            checks.get();
            assertTrue(mind.diagnostics().recent().isEmpty());
            assertEquals(Code.QUEUED, sensor.emit(1, 1, 5));
            assertEquals(1, mind.drain().size());
        }
    }

    @Test void highWaterAndExpiryDoNotRenewAReport() {
        var clock = new Clock(10);
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var sensor = new Sensor(mind, SOUND);
            assertEquals(Code.FUTURE, sensor.emit(1, 11, 12));
            assertEquals(Code.STALE, sensor.emit(1, 9, 10));
            assertEquals(Code.QUEUED, sensor.emit(2, 10, 11));
            assertEquals(Code.DUPLICATE, sensor.emit(2, 10, 20));
            assertEquals(Code.DUPLICATE, sensor.emit(1, 10, 20));
            clock.now++;
            assertTrue(mind.drain().isEmpty());
            assertEquals(2L, mind.diagnostics().counts().get(Code.STALE));
            assertEquals(Code.DUPLICATE, sensor.emit(2, 11, 20));
            assertEquals(Code.QUEUED, sensor.emit(3, 11, 20));
            assertTrue(mind.drain().isEmpty());
            clock.now++;
            assertEquals(1, mind.drain().size());
            clock.now = 9;
            assertThrows(IllegalStateException.class, mind::drain);
        }
    }

    @Test void saturatedInboxAndRingStayBounded() {
        var clock = new Clock(1);
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var sensor = new Sensor(mind, SOUND);
            for (int i = 1; i <= 256; i++) assertEquals(Code.QUEUED, sensor.emit(i, 1, 2));
            assertEquals(Code.DUPLICATE, sensor.emit(256, 1, 2));
            for (int i = 0; i < 20; i++) assertEquals(Code.OVERFLOW, sensor.emit(257, 1, 2));
            var snapshot = mind.diagnostics();
            assertEquals(256, mind.pending());
            assertEquals(256, snapshot.highWater());
            assertEquals(256, snapshot.recent().size());
            assertEquals(21, snapshot.overwritten());
            assertEquals(20L, snapshot.counts().get(Code.OVERFLOW));
            assertThrows(UnsupportedOperationException.class, snapshot.recent()::clear);
            assertThrows(UnsupportedOperationException.class, snapshot.counts()::clear);
            clock.now++;
            assertTrue(mind.drain().isEmpty());
            assertEquals(248, mind.pending(), "expired work still consumes the source budget");
            assertEquals(Code.QUEUED, sensor.emit(257, 2, 3));
        }
    }

    @Test void roundRobinAcrossSourcesThenCaptureOrdering() {
        var origins = new HashSet<Origin>();
        for (var source : Source.values()) {
            var context = new Context(SCOPE, CONTEXT.dimension(), 3, source.mode);
            origins.add(new Origin(context, source));
        }
        var clock = new Clock(20);
        try (var mind = new MindSession(SCOPE, clock, origins, true)) {
            for (var origin : origins) {
                var sensor = new Sensor(mind, origin);
                for (int i = 1; i <= 12; i++) sensor.emit(i, 20 - i, 50);
            }
            for (int tick = 0; tick < 2; tick++) {
                var batch = mind.drain();
                assertEquals(32, batch.size());
                var covered = EnumSet.noneOf(Source.class);
                long last = 0;
                for (var evidence : batch) {
                    var obs = evidence.report();
                    covered.add(obs.origin().source());
                    assertTrue(obs.validity().start() >= last);
                    last = obs.validity().start();
                }
                assertEquals(EnumSet.allOf(Source.class), covered);
                assertThrows(UnsupportedOperationException.class, batch::clear);
                assertTrue(mind.drain().isEmpty());
                clock.now++;
            }
            assertEquals(20, mind.pending());
        }
    }

    @Test void sameSourceCannotMultiplyItsBudgetAcrossDimensions() {
        var other = new Origin(new Context(SCOPE, "minecraft:the_nether", 3, Mode.ORDINARY), Source.PURSUER_SOUND);
        var clock = new Clock(1);
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND, other), true)) {
            var local = new Sensor(mind, SOUND);
            var remote = new Sensor(mind, other);
            for (int i = 1; i <= 8; i++) {
                assertEquals(Code.QUEUED, remote.emit(i, 1, 5));
                assertEquals(Code.QUEUED, local.emit(i, 1, 5));
            }
            var first = mind.drain();
            assertEquals(8, first.size());
            assertEquals(4, first.stream().filter(e -> CONTEXT.equals(e.context())).count());
            assertEquals(8, mind.pending());
            clock.now++;
            assertEquals(8, mind.drain().size());
        }
        var oversized = new HashSet<Origin>();
        for (int i = 1; i <= 65; i++)
            oversized.add(new Origin(new Context(SCOPE, "test:world", i, Mode.ORDINARY), Source.PURSUER_SOUND));
        assertThrows(IllegalArgumentException.class, () -> new MindSession(SCOPE, clock, oversized, true));
    }

    @Test void exactCellBoundariesUseFloorDivision() {
        assertEquals(new Cell(-1, -1, -2), Cell.fromBlock(-1, -4, -9));
        assertEquals(new Cell(1, 1, 0), Cell.fromBlock(8, 4, 7));
    }
}
