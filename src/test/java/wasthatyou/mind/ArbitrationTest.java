package wasthatyou.mind;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.foundation.Arbitration.State;
import wasthatyou.mind.foundation.DecisionTrace.Stage;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.knowledge.Knowledge.Changes;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.reasoning.DecisionEngine.Reason;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Stop;
import wasthatyou.mind.tools.Execution.*;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class ArbitrationTest {
    private final Clock clock = new Clock(100);
    private final MotionFixture motion = new MotionFixture();

    private MindSession open() {
        var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true);
        mind.tools().registerSimulation(motion);
        new Sensor(mind, SOUND).emit(1, 99, 400);
        mind.simulation().step(CONTEXT);
        return mind;
    }

    @Test void withdrawalWinsAgainstArrivalInSameTickAndDuplicateIsIgnored() {
        try (var mind = open()) {
            var loop = mind.simulation();
            var request = motion.last.request();
            var sample = request.evidence().orElseThrow();
            clock.now++;
            mind.drain(new Changes(1, Set.of(Address.of(sample.report())), List.of()));
            var result = motion.arrival(clock.now);
            motion.pending.addAll(List.of(result, result));
            var resolution = loop.step(CONTEXT).terminal().orElseThrow();
            assertFalse(resolution.objectiveMet());
            assertEquals(Optional.of(Stop.STALE), resolution.cancellation());
            assertEquals(Stop.STALE, motion.cancellation.reason());
            assertEquals(1, motion.cancellations);
            assertEquals(1L, loop.diagnostics().totals().get(Stage.LATE));
            assertEquals(1L, loop.diagnostics().totals().get(Stage.DUPLICATE));
            assertEquals(State.FREE, loop.state());
            assertEquals(0, mind.knowledgeMetrics().live());
        }
    }

    @Test void deadlineNeverTransfersOwnershipUntilMatchingCleanup() {
        try (var mind = open()) {
            var loop = mind.simulation();
            var late = motion.arrival(179);
            clock.now = 180;
            assertEquals(State.CANCELLING, loop.step(CONTEXT).state());
            assertEquals(Stop.DEADLINE, motion.cancellation.reason());
            clock.now = 200;
            new Sensor(mind, SOUND).emit(2, 200, 450);
            var held = loop.step(CONTEXT);
            assertEquals(State.ISOLATED, held.state());
            assertEquals(Reason.RESERVED, held.decision().orElseThrow().reason());
            assertEquals(1, motion.submissions);
            clock.now++;
            motion.pending.add(late);
            var result = loop.step(CONTEXT);
            assertFalse(result.terminal().orElseThrow().objectiveMet());
            assertEquals(State.FREE, result.state());
            clock.now = 210;
            assertEquals(State.RUNNING, loop.step(CONTEXT).state());
            assertEquals(2, motion.submissions);
        }
    }

    @Test void cancellationIsIdempotentAndSessionCloseInvalidatesTheLoop() {
        var mind = open();
        var loop = mind.simulation();
        assertThrows(IllegalArgumentException.class, () -> loop.cancel(Stop.DEADLINE));
        loop.cancel(Stop.PRIORITY_EXIT);
        loop.cancel(Stop.OWNER_LOST);
        assertEquals(1, motion.cancellations);
        assertEquals(Stop.PRIORITY_EXIT, motion.cancellation.reason());
        motion.acknowledgeCancellation(++clock.now);
        var terminal = loop.step(CONTEXT).terminal().orElseThrow();
        assertInstanceOf(Interrupted.class, terminal.observed().outcome());
        assertFalse(terminal.objectiveMet());
        mind.close();
        mind.close();
        assertEquals(1, motion.cancellations);
        assertThrows(IllegalStateException.class, () -> loop.step(CONTEXT));
        assertThrows(IllegalStateException.class, () -> loop.replay(motion.last.request()));
    }

    @Test void changingDimensionCancelsWithoutCrossingWorldOrEpisodeBoundaries() {
        try (var mind = open()) {
            var loop = mind.simulation();
            var other = new Context(SCOPE, "minecraft:the_nether", 3, Context.Mode.ORDINARY);
            clock.now++;
            assertEquals(State.CANCELLING, loop.step(other).state());
            assertEquals(Stop.DIMENSION_CHANGED, motion.cancellation.reason());
            assertThrows(IllegalStateException.class, () -> loop.step(CONTEXT));
            assertEquals(1, motion.submissions);
        }
    }

    @Test void wrongLeaseFutureAndForeignResultsCannotFinishAPendingRequest() {
        try (var mind = open()) {
            var loop = mind.simulation();
            var next = new Context(session(1, 8, 4), CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
            var foreign = request(admit(new Observation.Origin(next, Observation.Source.PURSUER_SOUND)));
            var other = new Accepted(V1, foreign, 1210, 1);
            var wrongLease = new Accepted(V1, motion.last.request(), 100, 2);
            var result = motion.arrival(102);
            motion.pending.add(new Result(V1, other, 1211, result.outcome(), 0, Set.of()));
            motion.pending.add(new Result(V1, wrongLease, 101, result.outcome(), 0, Set.of()));
            motion.pending.add(result);
            clock.now++;
            assertTrue(loop.step(CONTEXT).terminal().isEmpty());
            assertEquals(State.RUNNING, loop.state());
            assertThrows(IllegalArgumentException.class, () -> loop.replay(foreign));
            var first = motion.last.request();
            var collision = new ActionRequest(V1, first.sequence(), first.intent(), 2, first.window(), first.arguments());
            assertThrows(IllegalArgumentException.class, () -> loop.replay(collision));
            clock.now++;
            motion.pending.add(result);
            assertTrue(loop.step(CONTEXT).terminal().orElseThrow().objectiveMet());
            clock.now++;
            motion.pending.add(result);
            assertTrue(loop.step(CONTEXT).terminal().isEmpty());
            assertEquals(1L, loop.diagnostics().totals().get(Stage.TERMINAL));
            assertEquals(1L, loop.diagnostics().totals().get(Stage.DUPLICATE));
        }
    }

    @Test void failedSubmissionIsQuarantinedInsteadOfRetried() {
        motion.duringSubmit = () -> { throw new IllegalStateException("private_fault_detail"); };
        try (var mind = open()) {
            var loop = mind.simulation();
            var request = motion.last.request();
            assertEquals(State.ISOLATED, loop.state());
            assertTrue(loop.replay(request).isEmpty());
            clock.now += 10;
            assertEquals(State.ISOLATED, loop.step(CONTEXT).state());
            assertEquals(1, motion.submissions);
            motion.pending.add(motion.arrival(++clock.now));
            assertFalse(loop.step(CONTEXT).terminal().orElseThrow().objectiveMet());
            assertEquals(motion.last, loop.replay(request).orElseThrow());
            assertEquals(State.FREE, loop.state());
            assertFalse(loop.diagnostics().toString().contains("private_fault_detail"));
        }
    }

    @Test void resultOverflowAndCancelFaultRemainFailClosedThenRecover() {
        motion.duringCancel = () -> { throw new IllegalStateException("private_fault_detail"); };
        try (var mind = open()) {
            var loop = mind.simulation();
            motion.pending.addAll(Collections.nCopies(9, motion.arrival(++clock.now)));
            assertEquals(State.ISOLATED, loop.step(CONTEXT).state());
            assertEquals(1, motion.cancellations);
            assertEquals(1L, loop.diagnostics().totals().get(Stage.FAULT));
            assertFalse(loop.diagnostics().toString().contains("private_fault_detail"));
            motion.acknowledgeCancellation(++clock.now);
            assertEquals(State.FREE, loop.step(CONTEXT).state());
        }
    }

    @Test void executorRevocationOverridesContinuity() {
        try (var mind = open()) {
            motion.unavailable = Capability.Refusal.DENIED;
            clock.now++;
            assertEquals(State.CANCELLING, mind.simulation().step(CONTEXT).state());
            assertEquals(Stop.AUTHORITY_REVOKED, motion.cancellation.reason());
        }
    }

    @Test void adaptersCannotInvokeAnotherBindingOrAdvanceMemory() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            var other = new MotionFixture();
            var registry = mind.tools();
            registry.registerSimulation(motion);
            var secondary = new wasthatyou.mind.tools.ToolPort.Manifest(V1, Capability.ORBIT.tool,
                1, Set.of(Capability.ORBIT));
            registry.registerSimulation(new ExtensionTest.Adapter(secondary) {
                @Override public Snapshot snapshot(Context context, Capability capability, long tick) {
                    other.reads++;
                    return super.snapshot(context, capability, tick);
                }
            });
            var night = new Context(SCOPE, CONTEXT.dimension(), 3, Context.Mode.NIGHT_PATROL);
            var loop = mind.simulation();
            motion.duringSubmit = () -> {
                assertThrows(IllegalStateException.class, () -> registry.inspect(night, Capability.ORBIT));
                assertThrows(IllegalStateException.class, () -> loop.step(CONTEXT));
                assertThrows(IllegalStateException.class, mind::drain);
                assertThrows(IllegalStateException.class, mind::close);
            };
            motion.duringDrain = () -> registry.inspect(night, Capability.ORBIT);
            new Sensor(mind, SOUND).emit(1, 99, 300);
            assertEquals(State.RUNNING, loop.step(CONTEXT).state());
            clock.now++;
            assertEquals(State.CANCELLING, loop.step(CONTEXT).state());
            assertEquals(0, other.reads);
            assertEquals(1, motion.submissions);
        }
    }

    @Test void onceReleasedTheSimulatorStopsPollingTheIdleAdapter() {
        try (var mind = open()) {
            var loop = mind.simulation();
            var win = motion.arrival(++clock.now);
            motion.pending.add(win);
            assertTrue(loop.step(CONTEXT).terminal().orElseThrow().objectiveMet());
            motion.pending.add(win);
            for (int i = 0; i < 50; i++) {
                clock.now++;
                loop.step(CONTEXT);
            }
            assertEquals(2, motion.polls);
            assertEquals(1L, loop.diagnostics().totals().get(Stage.DUPLICATE));
            assertEquals(1, motion.submissions);
        }
    }

    @Test void closeCancelsOnceAndCannotReenter() {
        var mind = open();
        motion.duringCancel = () -> assertThrows(IllegalStateException.class, mind::close);
        mind.close();
        mind.close();
        assertEquals(Stop.SESSION_ENDED, motion.cancellation.reason());
        assertEquals(1, motion.cancellations);
    }
}
