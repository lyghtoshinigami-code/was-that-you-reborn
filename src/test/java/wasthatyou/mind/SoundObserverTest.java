package wasthatyou.mind;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.foundation.SoundObserver.Sample;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.reasoning.DecisionEngine;
import wasthatyou.mind.tools.Capability;
import static org.junit.jupiter.api.Assertions.*;

class SoundObserverTest {
    private static final String A = "minecraft:overworld", B = "minecraft:the_nether";
    private static final Cell CELL = new Cell(-1, 10, 4);
    private static final Sample FIRST = new Sample(A, CELL), SECOND = new Sample(B, CELL);
    private static final Context.Session SESSION = new Context.Session(Fixtures.SCOPE.identity(),
        Fixtures.SCOPE.token(), 1, Context.Environment.OBSERVER);

    @Test void onlyOrdinaryPositiveSoundCanEnterAndNoAdapterCanRun() {
        var context = new Context(SESSION, A, 1, Context.Mode.ORDINARY);
        for (var source : Source.values()) {
            if (source == Source.PURSUER_SOUND) continue;
            var origin = new Origin(new Context(SESSION, A, 1, source.mode), source);
            assertThrows(IllegalArgumentException.class, () -> new MindSession(SESSION, () -> 1, Set.of(origin), true));
        }
        var sound = new Origin(context, Source.PURSUER_SOUND);
        try (var session = new MindSession(SESSION, () -> 1, Set.of(sound), true)) {
            assertEquals(Code.DENIED, session.publisher(sound).publish(new Observation(Version.V1, sound, 1,
                new Window(1, 10), CELL, 0, Observation.Finding.REFUTED)));
            var adapter = new Fixtures.Probe();
            assertThrows(IllegalStateException.class, () -> session.tools().registerSimulation(adapter));
            assertThrows(IllegalStateException.class, session::simulation);
            assertEquals(0, adapter.submits);
            assertEquals(0, adapter.validations);
            assertEquals(14, session.tools().catalog().size());
            for (var tool : session.tools().catalog())
                assertEquals(Capability.Refusal.NOT_INTEGRATED, session.tools().inspect(context, tool).refusal().orElseThrow());
            assertTrue(session.drain().isEmpty());
        }
    }

    @Test void oneRevisionAcrossDimensionsAndManifestationsButNoCrossDimensionInference() {
        try (var observer = new SoundObserver(SESSION, Set.of(A, B))) {
            observer.tick(List.of(FIRST, FIRST, SECOND));
            var metrics = observer.summary().knowledge();
            assertEquals(1, metrics.revision());
            assertEquals(3, metrics.evidence().admitted());
            assertEquals(2, metrics.accepted());
            assertEquals(1, metrics.duplicates());
            assertEquals(1, observer.history().size());
            var first = observer.history().getFirst();
            assertEquals(1, first.considered());
            assertEquals(1, first.captured());
            assertEquals(401, first.deadline());
            assertEquals(DecisionEngine.Reason.UNAVAILABLE, first.reason());
            assertEquals(Capability.Refusal.NOT_INTEGRATED, first.refusal().orElseThrow());
            for (int i = 0; i < 10; i++) observer.tick(List.of(FIRST));
            var second = observer.history().getLast();
            assertEquals(11, second.revision());
            assertEquals(1, second.considered());
            assertEquals(3, second.evidence());
            assertEquals(2, observer.summary().intents());
        }
    }

    @Test void silenceAdvancesExpiryWithoutCreatingNewIntents() {
        try (var observer = new SoundObserver(SESSION, Set.of(A))) {
            observer.tick(List.of(SECOND));
            assertEquals(1, observer.summary().unknownDimension());
            assertTrue(observer.history().isEmpty());
            observer.tick(List.of(FIRST));
            for (int i = 1; i < SoundObserver.SOUND_TTL; i++) observer.tick(List.of());
            assertEquals(1, observer.summary().knowledge().live());
            observer.tick(List.of());
            assertEquals(0, observer.summary().knowledge().live());
            assertEquals(1, observer.summary().knowledge().expired());
            assertEquals(1, observer.summary().reviews());
        }
    }

    @Test void refusesUnboundedScopeAndOversizedInputBeforeChangingRevision() {
        assertThrows(IllegalArgumentException.class, () -> new SoundObserver(Fixtures.SCOPE, Set.of(A)));
        assertThrows(IllegalArgumentException.class, () -> new SoundObserver(SESSION, Set.of()));
        var dimensions = IntStream.range(0, 65).mapToObj(i -> "test:d" + i).collect(Collectors.toSet());
        assertThrows(IllegalArgumentException.class, () -> new SoundObserver(SESSION, dimensions));
        var observer = new SoundObserver(SESSION, Set.of(A));
        assertThrows(IllegalArgumentException.class,
            () -> observer.tick(Collections.nCopies(SoundObserver.CAPTURE_LIMIT + 1, FIRST)));
        assertEquals(0, observer.summary().ticks());
        observer.close();
        observer.close();
        assertThrows(IllegalStateException.class, () -> observer.tick(List.of(FIRST)));
    }

    private record Replay(SoundObserver.Summary state, List<SoundObserver.Review> history) {}

    private static Replay replay() {
        try (var observer = new SoundObserver(SESSION, Set.of(A, B))) {
            for (int i = 0; i < 125; i++) {
                observer.tick(i % 5 == 0 ? List.of(FIRST, SECOND) : List.of());
            }
            return new Replay(observer.summary(), observer.history());
        }
    }

    @Test void oneHundredReplaysIncludeDecisionsDropsAndRevisions() {
        var expected = replay();
        assertThrows(UnsupportedOperationException.class, () -> expected.history().clear());
        assertEquals(13, expected.history().size());
        for (int i = 1; i < 100; i++) assertEquals(expected, replay());
    }
}
