package wasthatyou.mind;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.DecisionTrace;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.foundation.Simulation;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.reasoning.DecisionEngine.Choice;
import wasthatyou.mind.reasoning.DecisionEngine.Reason;
import wasthatyou.mind.reasoning.Planner;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Execution;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class ReasoningTest {
    private final Clock clock = new Clock(100);
    private final MotionFixture motion = new MotionFixture();

    @Test void noEvidenceOrUnavailableToolProducesNoRequest() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var loop = mind.simulation();
            var first = loop.step(CONTEXT);
            assertEquals(Reason.INSUFFICIENT, first.decision().orElseThrow().reason());
            assertTrue(first.receipt().isEmpty());
            new Sensor(mind, SOUND).emit(1, 100, 200);
            clock.now = 109;
            assertTrue(loop.step(CONTEXT).decision().isEmpty());
            clock.now++;
            var waiting = loop.step(CONTEXT).decision().orElseThrow();
            assertEquals(Choice.WAIT, waiting.choice());
            assertEquals(Reason.UNAVAILABLE, waiting.reason());
            assertEquals(Capability.Refusal.NOT_INTEGRATED, waiting.considered().getFirst().refusal().orElseThrow());
            assertTrue(waiting.plan().isEmpty());
            mind.tools().registerSimulation(motion);
            clock.now = 120;
            assertEquals(Choice.START, loop.step(CONTEXT).decision().orElseThrow().choice());
        }
    }

    @Test void negativeOrContradictoryEvidenceCannotBecomeAnObjective() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            mind.tools().registerSimulation(motion);
            var report = observation(SOUND, 1, 100, 150);
            mind.publisher(SOUND).publish(new Observation(V1, SOUND, 1, report.validity(), report.cell(),
                9, Observation.Finding.REFUTED));
            var loop = mind.simulation();
            assertEquals(Reason.INSUFFICIENT, loop.step(CONTEXT).decision().orElseThrow().reason());
            clock.now += 10;
            new Sensor(mind, SOUND).emit(2, 100, 150);
            assertEquals(Reason.INSUFFICIENT, loop.step(CONTEXT).decision().orElseThrow().reason());
            assertEquals(0, motion.submissions);
            assertEquals(0, motion.reads);
        }
    }

    @Test void waitWhenThereIsNoTickLeftForAnOutcome() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            mind.tools().registerSimulation(motion);
            new Sensor(mind, SOUND).emit(1, 100, 101);
            var choice = mind.simulation().step(CONTEXT).decision().orElseThrow();
            assertEquals(Reason.INSUFFICIENT_WINDOW, choice.reason());
            assertTrue(choice.plan().isEmpty());
            assertEquals(0, motion.submissions);
            assertEquals(0, motion.reads);
        }
    }

    @Test void recencyDeadlineAndBudgetDetermineThePlan() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            mind.tools().registerSimulation(motion);
            var sensor = new Sensor(mind, SOUND);
            for (int i = 1; i <= 8; i++) sensor.emit(i, 92 + i, i == 8 ? 117 : 200);
            var loop = mind.simulation();
            var frame = loop.step(CONTEXT);
            var choice = frame.decision().orElseThrow();
            var plan = choice.plan().orElseThrow();
            assertEquals(Choice.START, choice.choice());
            assertEquals(8, choice.considered().size());
            assertEquals(6, choice.considered().stream().filter(o -> o.reason() == Reason.OLDER_SIGNAL).count());
            assertEquals(8, plan.goal().id());
            assertEquals(Capability.Effect.ARRIVAL, plan.goal().expected());
            assertEquals(117, plan.deadline());
            assertEquals(List.of(Planner.Alternative.WAIT), plan.alternatives());
            assertEquals(Set.of(Planner.Condition.values()), plan.conditions());
            assertEquals(new Window(100, 117), plan.steps().getFirst().window());
            assertTrue(plan.steps().getFirst().cancelOn().contains(Capability.Stop.STALE));
            assertEquals(1, loop.diagnostics().events().stream().filter(e -> e.stage() == DecisionTrace.Stage.DECISION)
                .findFirst().orElseThrow().deferred());
            assertThrows(UnsupportedOperationException.class, plan.premises()::clear);
            assertThrows(UnsupportedOperationException.class, choice.considered()::clear);
            assertSame(frame, loop.step(CONTEXT));
            assertEquals(1, motion.submissions);
            assertEquals(motion.last, loop.replay(motion.last.request()).orElseThrow());
        }
    }

    @Test void commitmentSurvivesUnrelatedRevisionsAndExcludesAnotherMotion() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var sensor = new Sensor(mind, SOUND);
            sensor.emit(1, 90, 300);
            mind.tools().registerSimulation(motion);
            var loop = mind.simulation();
            var first = loop.step(CONTEXT);
            clock.now += 10;
            sensor.emit(2, 110, 300);
            var next = loop.step(CONTEXT);
            assertNotEquals(first.revision(), next.revision());
            var decision = next.decision().orElseThrow();
            assertEquals(Choice.CONTINUE, decision.choice());
            assertEquals(Reason.RESERVED, decision.considered().getFirst().reason());
            assertEquals(first.decision().orElseThrow().plan(), decision.plan());
            assertEquals(1, motion.submissions);
            assertEquals(0, motion.cancellations);
            motion.pending.add(motion.arrival(111));
            clock.now++;
            var done = loop.step(CONTEXT);
            assertTrue(done.terminal().orElseThrow().objectiveMet());
            assertTrue(done.decision().isEmpty());
            clock.now = 120;
            assertEquals(2, loop.step(CONTEXT).decision().orElseThrow().plan().orElseThrow().goal().id());
        }
    }

    @Test void finalVetoAndSubmissionRefusalAreBothBinding() {
        for (boolean preflight : List.of(true, false)) {
            var fake = new MotionFixture();
            if (preflight) fake.veto = Capability.Refusal.NO_ROUTE;
            else fake.reject = Capability.Refusal.BUSY;
            try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
                mind.tools().registerSimulation(fake);
                new Sensor(mind, SOUND).emit(1, 99, 300);
                var loop = mind.simulation();
                var result = loop.step(CONTEXT);
                var refusal = assertInstanceOf(Execution.Rejected.class, result.receipt().orElseThrow());
                assertEquals(preflight ? fake.veto : fake.reject, refusal.reason());
                assertEquals(preflight ? 0 : 1, fake.submissions);
                assertTrue(result.terminal().isEmpty());
                assertEquals(result.receipt(), loop.replay(refusal.request()));
                clock.now += 10;
                assertEquals(Reason.ALREADY_TRIED, loop.step(CONTEXT).decision().orElseThrow().reason());
                assertEquals(1, fake.validations);
            }
        }
    }

    @Test void noGameOrForeignSessionMayEnterTheLoop() {
        var game = new Context.Session(SCOPE.identity(), SCOPE.token(), 4, Context.Environment.GAME);
        try (var mind = new MindSession(game, clock, Set.of(), true)) {
            assertThrows(IllegalStateException.class, mind::simulation);
        }
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var other = new Context(session(1, 8, 4), CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
            assertThrows(IllegalArgumentException.class, () -> mind.simulation().step(other));
            assertEquals(0, mind.knowledgeMetrics().revision());
        }
    }

    record Replay(List<Simulation.Frame> frames, DecisionTrace.Snapshot trace) {}

    @Test void oneHundredNativeReplaysPreserveDecisionAndOutcome() {
        var reference = run(true);
        for (int i = 0; i < 100; i++) assertEquals(reference, run(true), "run " + i);
        var quiet = run(false);
        assertEquals(reference.frames(), quiet.frames());
        assertTrue(quiet.trace().events().isEmpty());
        assertThrows(UnsupportedOperationException.class, reference.trace().events()::clear);
        for (var event : reference.trace().events()) {
            String text = event.toString();
            assertTrue(text.getBytes(StandardCharsets.UTF_8).length <= 512);
            assertFalse(text.contains(CONTEXT.dimension()));
            assertFalse(text.contains("Cell["));
            assertFalse(text.contains(SCOPE.token().toString()));
        }
    }

    private Replay run(boolean tracing) {
        var time = new Clock(1201);
        var executor = new MotionFixture();
        try (var mind = new MindSession(SCOPE, time, Set.of(SOUND), tracing)) {
            var sensor = new Sensor(mind, SOUND);
            sensor.emit(31, 1200, 1600);
            mind.tools().registerSimulation(executor);
            var loop = mind.simulation();
            var opened = loop.step(CONTEXT);
            time.now = 1211;
            var running = loop.step(CONTEXT);
            time.now = 1241;
            executor.pending.add(executor.arrival(time.now));
            var closed = loop.step(CONTEXT);
            time.now++;
            var waiting = loop.step(CONTEXT);
            assertEquals(1, executor.submissions);
            assertEquals(Reason.ALREADY_TRIED, waiting.decision().orElseThrow().reason());
            return new Replay(List.of(opened, running, closed, waiting), loop.diagnostics());
        }
    }
}
