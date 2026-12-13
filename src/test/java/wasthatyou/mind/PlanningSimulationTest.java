package wasthatyou.mind;

import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.Arbitration.State;
import wasthatyou.mind.foundation.DecisionTrace.Stage;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge.Limits;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Execution.Accepted;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class PlanningSimulationTest {
    private static final int TICKS = 50_000;

    @Test void sustainedReasoningAndOverloadAreBounded() {
        simulate(false);
        simulate(true);
    }

    private static void simulate(boolean pressure) {
        var limits = pressure ? new Limits(64, 32) : Limits.DEFAULT;
        var clock = new Clock(0);
        var executor = new MotionFixture();
        var samples = new long[TICKS];
        var decisions = new long[TICKS / 10];
        int cycles = 0;
        long sequence = 0;
        int completed = 0;
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true, limits)) {
            mind.tools().registerSimulation(executor);
            var input = mind.publisher(SOUND);
            var loop = mind.simulation();
            ActionRequest first = null;
            for (int tick = 0; tick < TICKS; tick++) {
                clock.now = tick;
                executor.veto = pressure && tick % 40 == 0 ? Refusal.NO_ROUTE : null;
                long start = System.nanoTime();
                int count = pressure ? 8 : tick % 10 == 0 ? 1 : 0;
                for (int j = 0; j < count; j++) {
                    sequence++;
                    input.publish(new Observation(V1, SOUND, sequence, new Window(tick, tick + 50),
                        new Cell(j, 0, tick), sequence, Observation.Finding.DETECTED));
                }
                var frame = loop.step(CONTEXT);
                samples[tick] = System.nanoTime() - start;
                if (frame.decision().isPresent()) {
                    decisions[cycles++] = samples[tick];
                    assertTrue(frame.decision().get().considered().size() <= 8);
                }
                if (frame.receipt().orElse(null) instanceof Accepted accepted) {
                    if (first == null) first = accepted.request();
                    var result = executor.arrival(tick + 1L);
                    executor.pending.add(result);
                    if (pressure) executor.pending.add(result);
                }
                if (frame.terminal().isPresent()) {
                    assertTrue(frame.terminal().get().objectiveMet());
                    completed++;
                }
                assertEquals(0, mind.pending());
                assertTrue(mind.knowledgeMetrics().occupied() <= limits.slots());
            }
            assertEquals(TICKS / 10, cycles);
            assertEquals(pressure ? 3750 : 5000, completed);
            assertEquals(completed, executor.submissions);
            assertEquals(State.FREE, loop.state());
            var trace = loop.diagnostics();
            assertEquals(256, trace.events().size());
            assertTrue(trace.overwritten() > 0);
            assertEquals((long) completed, trace.totals().get(Stage.TERMINAL));
            if (pressure) assertEquals((long) completed, trace.totals().get(Stage.DUPLICATE));
            var evicted = first;
            assertThrows(IllegalArgumentException.class, () -> loop.replay(evicted));
            assertEquals(executor.last, loop.replay(executor.last.request()).orElseThrow());
            var memory = mind.knowledgeMetrics();
            assertEquals(pressure, memory.saturation() > 0);
            assertEquals(sequence, memory.accepted() + memory.saturation());
            Arrays.sort(samples);
            Arrays.sort(decisions);
            System.out.printf("planning slots=%d ticks=%d signals=%d acceptedFacts=%d full=%d peak=%d decisions=%d "
                    + "terminals=%d ns p50=%d p95=%d p99=%d max=%d decisionP95=%d decisionP99=%d%n",
                limits.slots(), TICKS, sequence, memory.accepted(), memory.saturation(), memory.peak(), cycles,
                completed, samples[TICKS / 2 - 1], samples[TICKS * 95 / 100 - 1], samples[TICKS * 99 / 100 - 1],
                samples[TICKS - 1], decisions[cycles * 95 / 100 - 1], decisions[cycles * 99 / 100 - 1]);
        }
    }
}
