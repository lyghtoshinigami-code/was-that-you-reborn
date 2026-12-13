package wasthatyou.mind;

import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge.Limits;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Finding;
import wasthatyou.mind.perception.Observation.Purpose;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class LongSimulationTest {
    private static final int TICKS = 50_000;
    private static final int TTL = 24;
    private static final int INPUTS = 4;

    @Test void steadyAndSaturatedStoresRemainBounded() {
        simulate(Limits.DEFAULT);
        simulate(new Limits(64, 32));
    }

    private static void simulate(Limits limits) {
        var clock = new Clock(0);
        long[] times = new long[TICKS];
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true, limits)) {
            var writer = mind.publisher(SOUND);
            var reader = mind.reader(CONTEXT, Purpose.INVESTIGATE);
            for (int i = 0; i < TICKS; i++) {
                clock.now = i;
                long start = System.nanoTime();
                for (int j = 0; j < INPUTS; j++) {
                    long id = (long) i * INPUTS + j + 1;
                    writer.publish(new Observation(V1, SOUND, id, new Window(i, i + TTL),
                        new Cell(j, 1, i), id, Finding.DETECTED));
                }
                mind.drain();
                var view = reader.snapshot();
                times[i] = System.nanoTime() - start;
                var metrics = mind.knowledgeMetrics();
                assertEquals(i + 1, view.revision());
                assertEquals(metrics.live(), view.entries().size());
                assertTrue(metrics.occupied() <= limits.slots());
                assertTrue(metrics.causalKeys() <= limits.slots() + limits.staleMarkers());
                assertTrue(metrics.staleMarkers() <= limits.staleMarkers());
                assertTrue(metrics.inspected() <= 2 * limits.slots());
                assertEquals(0, mind.pending());
            }
            var end = mind.knowledgeMetrics();
            assertEquals((long) TICKS * INPUTS, end.evidence().admitted());
            assertEquals(end.evidence().admitted(), end.accepted() + end.saturation());
            assertEquals(Math.min(limits.slots(), TTL * INPUTS), end.peak());
            assertEquals(limits.slots() < TTL * INPUTS, end.saturation() > 0);
            assertEquals(256, mind.diagnostics().recent().size());
            clock.now += TTL;
            mind.drain();
            var cleared = mind.knowledgeMetrics();
            assertEquals(0, cleared.occupied());
            assertEquals(end.accepted(), cleared.expired());
            assertEquals(limits.staleMarkers(), cleared.staleMarkers());
            assertEquals(limits.staleMarkers(), cleared.causalKeys());
            Arrays.sort(times);
            System.out.printf("slots=%d ticks=%d admitted=%d accepted=%d full=%d peak=%d expired=%d "
                    + "markers=%d ns p50=%d p95=%d p99=%d max=%d%n",
                limits.slots(), TICKS, end.evidence().admitted(), end.accepted(), end.saturation(),
                end.peak(), cleared.expired(), cleared.staleMarkers(), times[TICKS / 2 - 1],
                times[TICKS * 95 / 100 - 1], times[TICKS * 99 / 100 - 1], times[TICKS - 1]);
        }
    }
}
