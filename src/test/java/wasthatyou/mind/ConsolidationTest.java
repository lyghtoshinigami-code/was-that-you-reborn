package wasthatyou.mind;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.Observation;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;

class ConsolidationTest {
    private static final Cell REGION = new Cell(8, 13, -9);
    private final Clock clock = new Clock(1);
    private final RegionalMemory history = new RegionalMemory(SCOPE.identity());
    private long sequence;

    private MindSession open() {
        var session = new MindSession(SCOPE, clock, Set.of(SOUND), false);
        session.attachHistory(history);
        return session;
    }

    private Observation report(MindSession session, long capture, long cause, Observation.Finding finding) {
        var observation = new Observation(Version.V1, SOUND, ++sequence, new Window(capture, capture + 400),
            REGION, cause, finding);
        session.publisher(SOUND).publish(observation);
        return observation;
    }

    private Observation sample(MindSession session, long at) {
        clock.now = at;
        var report = report(session, at, 0, Observation.Finding.DETECTED);
        session.drain();
        return report;
    }

    @Test void onlyFreshCanonicalIndependentPairsCanSupportARegion() {
        try (var session = open()) {
            report(session, 1, 11, Observation.Finding.DETECTED);
            report(session, 1, 21, Observation.Finding.DETECTED);
            session.drain();
            clock.now = 41;
            report(session, 41, 21, Observation.Finding.DETECTED);
            session.drain();
            assertEquals(0, history.active());
            sample(session, 42);
            assertEquals(1, history.active());
            assertEquals(2, history.history(SCOPE.identity(), CONTEXT.dimension(), REGION,
                Observation.Claim.SOUND_AT).orElseThrow().independentEpisodes());
            assertTrue(history.history(SCOPE.identity(), "test:other", REGION, Observation.Claim.SOUND_AT).isEmpty());
            assertTrue(history.history(SCOPE.identity(), CONTEXT.dimension(), REGION, Observation.Claim.SIGHT_AT).isEmpty());
            assertTrue(history.history(Fixtures.session(3, 2, 1).identity(), CONTEXT.dimension(), REGION,
                Observation.Claim.SOUND_AT).isEmpty());
        }
    }

    @Test void burstsSilenceExpiryAndNewGenerationCannotManufactureCorroboration() {
        try (var session = open()) {
            for (int i = 1; i < 100; i++) sample(session, i);
            sample(session, 500);
            assertEquals(0, history.active());
        }
        try (var session = open()) {
            sample(session, 550);
            assertEquals(0, history.active());
            sample(session, 590);
            assertEquals(1, history.active());
            clock.now = 1000;
            session.drain();
            assertEquals(0, session.knowledgeMetrics().live());
            assertEquals(1, history.active());
            clock.now = 590 + RegionalMemory.RETENTION;
            session.drain();
            assertEquals(0, history.occupied());
            assertEquals(1, history.totals().expired());
        }
    }

    @Test void exactCounterEvidenceSurvivesReopeningAndNeedsAFreshPair() {
        try (var session = open()) {
            sample(session, 1);
            sample(session, 41);
            clock.now = 42;
            report(session, 1, 0, Observation.Finding.REFUTED);
            session.drain();
            assertEquals(1, history.totals().disputed());
            assertEquals(0, history.active());
        }
        var restored = new RegionalMemory(history.snapshot());
        assertEquals(RegionalMemory.State.DISPUTED, restored.snapshot().records().getFirst().state());
        assertTrue(restored.history(SCOPE.identity(), CONTEXT.dimension(), REGION, Observation.Claim.SOUND_AT).isEmpty());
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            session.attachHistory(restored);
            assertTrue(session.reader(CONTEXT, Observation.Purpose.INVESTIGATE).snapshot().entries().isEmpty());
            sample(session, 44);
            assertEquals(0, restored.active());
            sample(session, 84);
            assertEquals(1, restored.active());
        }
    }

    @Test void withdrawnPremiseInvalidatesWithoutRewritingThePriorSnapshot() {
        try (var session = open()) {
            var first = sample(session, 1);
            sample(session, 41);
            var before = history.snapshot();
            clock.now++;
            session.drain(new Knowledge.Changes(2, Set.of(Knowledge.Address.of(first)), List.of()));
            assertEquals(1, history.totals().withdrawn());
            assertEquals(0, history.active());
            assertEquals(1, new RegionalMemory(before).active());
            assertThrows(UnsupportedOperationException.class, () -> before.records().clear());
        }
    }

    @Test void anotherEpisodeAtTheSameCellAndTickCannotInvalidateTheActualWitness() {
        var other = new Observation.Origin(new Context(SCOPE, CONTEXT.dimension(), 4, Context.Mode.ORDINARY),
            Observation.Source.PURSUER_SOUND);
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND, other), false)) {
            session.attachHistory(history);
            var alternate = new Observation(Version.V1, other, 1, new Window(1, 401), REGION);
            session.publisher(other).publish(alternate);
            sample(session, 1);
            sample(session, 41);
            clock.now++;
            session.drain(new Knowledge.Changes(2, Set.of(Knowledge.Address.of(alternate)), List.of()));
            assertEquals(1, history.active());
            assertEquals(0, history.totals().withdrawn());
        }
    }

    @Test void crowdedWorkingMemoryCannotPromoteRejectedFacts() {
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND), false, new Knowledge.Limits(1, 0))) {
            session.attachHistory(history);
            sample(session, 1);
            sample(session, 41);
            assertEquals(1, session.knowledgeMetrics().saturation());
            assertEquals(0, history.occupied());
        }
    }

    @Test void writersAndScopesCannotBeMixed() {
        try (var session = open(); var other = new MindSession(SCOPE, clock, Set.of(), false)) {
            assertThrows(IllegalStateException.class, () -> other.attachHistory(history));
            assertThrows(IllegalStateException.class, () -> session.attachHistory(history));
            var foreign = new RegionalMemory(new Context.Identity(new java.util.UUID(4, 7)));
            assertThrows(IllegalStateException.class, () -> other.attachHistory(foreign));
        }
    }

    @Test void sustainedGrowthHasAStableCapAndDeterministicEviction() {
        try (var session = open()) {
            long started = System.nanoTime();
            for (int region = 0; region < 2000; region++) {
                for (int i = 0; i < 2; i++) {
                    clock.now += 40;
                    session.publisher(SOUND).publish(new Observation(Version.V1, SOUND, ++sequence,
                        new Window(clock.now, clock.now + 400), new Cell(region, 10, 5)));
                    session.drain();
                    assertTrue(history.occupied() <= RegionalMemory.CAPACITY);
                }
            }
            assertEquals(512, history.active());
            assertEquals(1488, history.totals().evicted());
            assertEquals(1488, history.snapshot().records().getFirst().region().cell().x());
            assertEquals(history.snapshot(), new RegionalMemory(history.snapshot()).snapshot());
            System.out.printf("regional elapsedNs=%d promotions=%d occupied=%d evicted=%d%n",
                System.nanoTime() - started, history.totals().promoted(), history.occupied(), history.totals().evicted());
        }
    }
}
