package wasthatyou.mind;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.FutureTask;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge.*;
import wasthatyou.mind.knowledge.KnowledgeMetrics;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.*;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;
import static wasthatyou.mind.knowledge.Knowledge.Rule.*;

class KnowledgeLimitsTest {
    private final Clock clock = new Clock(10);

    @Test void aFullStoreKeepsLiveSupportAndReservesSpaceForConflicts() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true, new Limits(2, 1))) {
            var writer = mind.publisher(SOUND);
            var reader = mind.reader(CONTEXT, Purpose.INVESTIGATE);
            var first = observation(SOUND, 1, 8, 11);
            var second = observation(SOUND, 2, 9, 12);
            var third = observation(SOUND, 3, 10, 13);
            writer.publish(first);
            writer.publish(second);
            writer.publish(third);
            writer.publish(new Observation(V1, SOUND, 4, second.validity(), second.cell(), 7, Finding.REFUTED));
            mind.drain();
            var metrics = mind.knowledgeMetrics();
            assertEquals(2, metrics.peak());
            assertEquals(2, metrics.occupied());
            assertEquals(1, metrics.saturation());
            assertEquals(1, metrics.disputed());
            assertEquals(Set.of(Address.of(first)), reader.snapshot().entries().keySet());
            clock.now++;
            writer.publish(observation(SOUND, 5, 11, 13));
            mind.drain();
            assertEquals(2, mind.knowledgeMetrics().occupied());
            assertEquals(Status.STALE, reader.snapshot().lookup(Address.of(first)).status());
            clock.now++;
            mind.drain();
            assertEquals(1, mind.knowledgeMetrics().staleMarkers());
            assertEquals(Status.UNKNOWN, reader.snapshot().lookup(Address.of(first)).status());
        }
    }

    @Test void retentionStartsAtCaptureAndIsNeverExtendedByAReader() {
        assertThrows(IllegalArgumentException.class, () -> new Limits(1025, 0));
        assertThrows(IllegalArgumentException.class, () -> new Limits(1, 257));
        assertThrows(IllegalArgumentException.class, () -> new Limits(1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Limits(1, 0, 1201));
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), false, new Limits(4, 0, 5))) {
            var sensor = new Sensor(mind, SOUND);
            sensor.emit(1, 5, 100);
            sensor.emit(2, 6, 100);
            mind.drain();
            var reader = mind.reader(CONTEXT, Purpose.INVESTIGATE);
            assertEquals(1, mind.knowledgeMetrics().tooOld());
            assertEquals(new Window(10, 11), reader.snapshot().entries().values().iterator().next().validity());
            clock.now++;
            mind.drain();
            assertTrue(reader.snapshot().entries().isEmpty());
            assertEquals(0, mind.knowledgeMetrics().staleMarkers());
        }
    }

    @Test void causalReplayDoesNotResurrectExpiredSupportUnderANewTick() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            var writer = mind.publisher(SOUND);
            var cell = new Cell(1, 2, 3);
            writer.publish(new Observation(V1, SOUND, 1, new Window(10, 11), cell, 17, Finding.DETECTED));
            mind.drain();
            clock.now++;
            writer.publish(new Observation(V1, SOUND, 2, new Window(11, 20), cell, 17, Finding.DETECTED));
            mind.drain();
            assertEquals(1, mind.knowledgeMetrics().duplicates());
            assertEquals(0, mind.knowledgeMetrics().live());
        }
    }

    @Test void scopedReadersCannotFollowAnotherSaveOrReopening() throws Exception {
        var otherDimension = new Context(SCOPE, "minecraft:the_nether", 3, Context.Mode.ORDINARY);
        var otherEpisode = new Context(SCOPE, CONTEXT.dimension(), 4, Context.Mode.ORDINARY);
        var secondary = new Origin(otherDimension, Source.PURSUER_SOUND);
        var mind = new MindSession(SCOPE, clock, Set.of(SOUND, secondary), true);
        var primary = mind.reader(CONTEXT, Purpose.INVESTIGATE);
        var writer = mind.publisher(SOUND);
        var sample = observation(SOUND, 1, 10, 20);
        writer.publish(sample);
        mind.drain();
        var frozen = primary.snapshot();
        var address = Address.of(sample);
        assertEquals(1, frozen.entries().size());
        for (var ctx : Set.of(otherDimension, otherEpisode)) {
            var other = mind.reader(ctx, Purpose.INVESTIGATE).snapshot();
            assertTrue(other.entries().isEmpty());
            assertEquals(Status.UNKNOWN, other.lookup(address).status());
        }
        clock.now++;
        var foreign = new Address(otherDimension, address.claim(), address.cell(), 10, REGIONAL_SIGNAL);
        mind.drain(new Changes(1, Set.of(), List.of(new Proposal(V1, foreign, List.of(address)))));
        assertEquals(1, mind.knowledgeMetrics().rejectedProposals());
        for (var scope : Set.of(session(2, 7, 4), session(1, 8, 4), session(1, 7, 5))) {
            var ctx = new Context(scope, CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
            assertThrows(IllegalArgumentException.class, () -> mind.reader(ctx, Purpose.INVESTIGATE));
            try (var other = new MindSession(scope, clock, Set.of(), true)) {
                assertTrue(other.reader(ctx, Purpose.INVESTIGATE).snapshot().entries().isEmpty());
            }
        }
        var task = new FutureTask<Void>(() -> {
            assertThrows(IllegalStateException.class, primary::snapshot);
            assertThrows(IllegalStateException.class, () -> mind.drain(Changes.empty(2)));
            assertEquals(Status.KNOWN, frozen.lookup(address).status());
            return null;
        });
        Thread.startVirtualThread(task);
        task.get();
        mind.close();
        assertThrows(IllegalStateException.class, primary::snapshot);
        assertThrows(IllegalStateException.class, () -> writer.publish(sample));
        assertThrows(IllegalStateException.class, mind::knowledgeMetrics);
        assertEquals(1, frozen.entries().size());
    }

    @Test void metricsContainNoPayloadOrUnboundedKeys() {
        var sensitive = new Context(SCOPE, "test:private_sentinel", 3990123, Context.Mode.ORDINARY);
        var origin = new Origin(sensitive, Source.PURSUER_SOUND);
        try (var mind = new MindSession(SCOPE, clock, Set.of(origin), true)) {
            var report = new Observation(V1, origin, 1, new Window(10, 20),
                new Cell(781019, 182708, 475018), 5912987, Finding.DETECTED);
            mind.publisher(origin).publish(report);
            mind.drain();
            var metrics = mind.knowledgeMetrics();
            assertThrows(UnsupportedOperationException.class, metrics.bySource()::clear);
            assertThrows(UnsupportedOperationException.class, metrics.evidence().reasons()::clear);
            var trace = metrics.toString() + mind.diagnostics();
            for (var secret : List.of(sensitive.dimension(), SCOPE.token().toString(), SCOPE.identity().save().toString(),
                    "3990123", "781019", "182708", "475018", "5912987"))
                assertFalse(trace.contains(secret));
            for (var type : Set.of(KnowledgeMetrics.class, metrics.evidence().getClass())) {
                for (var field : type.getRecordComponents()) {
                    assertTrue(Set.of(long.class, int.class, V1.getClass(), Map.class, metrics.evidence().getClass())
                        .contains(field.getType()));
                }
            }
        }
    }

    record Trace(Map<Address, Entry> entries, KnowledgeMetrics metrics, Diagnostics.Snapshot diagnostics) {}

    private Trace replay(boolean reverse) {
        var time = new Clock(12);
        var sight = new Origin(CONTEXT, Source.OTHER_SIGHT);
        try (var mind = new MindSession(SCOPE, time, Set.of(SOUND, sight), true)) {
            var sensor = new Sensor(mind, SOUND);
            var other = new Sensor(mind, sight);
            if (reverse) other.emit(1, 11, 40);
            sensor.emit(1, 10, 30);
            if (!reverse) other.emit(1, 11, 40);
            var batch = mind.drain();
            var fact = Address.of(batch.getFirst().report());
            var proposal = new Proposal(V1, fact.with(REGIONAL_SIGNAL), List.of(fact));
            assertThrows(IllegalArgumentException.class, () -> new Changes(1, Set.of(), Collections.nCopies(9, proposal)));
            time.now++;
            mind.drain(new Changes(1, Set.of(), List.of(proposal)));
            var projected = mind.reader(CONTEXT, Purpose.INVESTIGATE).snapshot();
            assertEquals(2, projected.entries().size());
            assertEquals(2, projected.revision());
            return new Trace(projected.entries(), mind.knowledgeMetrics(), mind.diagnostics());
        }
    }

    @Test void oneHundredIdenticalKnowledgeRevisionsAndCanonicalOrderAcrossSources() {
        var expected = replay(false);
        for (int run = 1; run <= 100; run++) assertEquals(expected, replay(false));
        var reversed = replay(true);
        assertEquals(expected.entries(), reversed.entries());
        assertEquals(expected.metrics(), reversed.metrics());
    }
}
