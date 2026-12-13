package wasthatyou.mind;

import java.util.List;
import java.util.Set;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.knowledge.Knowledge.*;
import wasthatyou.mind.knowledge.Memory;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.*;
import wasthatyou.mind.perception.Stimulus;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Arguments;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Intent;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;
import static wasthatyou.mind.knowledge.Knowledge.Rule.*;

class SharedKnowledgeTest {
    private static final Cell HERE = new Cell(4, 16, -2);
    private static final Origin SIGHT = new Origin(CONTEXT, Source.PURSUER_SIGHT);
    private static final Origin OTHER = new Origin(CONTEXT, Source.OTHER_SIGHT);
    private final Clock clock = new Clock(12);

    private static Observation report(Origin origin, long sequence, long cause, long at, long end, Finding finding) {
        return new Observation(V1, origin, sequence, new Window(at, end), HERE, cause, finding);
    }

    private static Proposal derive(Address target, Address... parents) {
        return new Proposal(V1, target, List.of(parents));
    }

    private static Address sound(long at) { return new Address(CONTEXT, Claim.SOUND_AT, HERE, at, OCCURRENCE); }

    private static List<Proposal> chain() {
        var first = sound(10).with(REGIONAL_SIGNAL);
        var second = sound(11).with(REGIONAL_SIGNAL);
        var repeated = sound(11).with(REPEATED_SIGNAL);
        // Forward dependencies in intentionally reversed order.
        return List.of(derive(repeated.with(POSSIBLE_RECURRENCE), repeated),
            derive(repeated, first, second), derive(first, sound(10)), derive(second, sound(11)));
    }

    private static void seed(MindSession mind) {
        var sensor = new Sensor(mind, SOUND);
        sensor.emit(1, 10, 20);
        sensor.emit(2, 11, 21);
        mind.drain(new Changes(0, Set.of(), chain()));
    }

    record ReportingTool(Memory.Publisher output) {
        Code observe(Observation observation) { return output.publish(observation); }
    }
    record ReviewingTool(Memory.Operational input) {
        Memory.Revision review() { return input.snapshot(); }
    }

    @Test void twoSimulatedToolsShareOnlyCommittedScopedValues() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(OTHER), true)) {
            var observer = new ReportingTool(mind.publisher(OTHER));
            var reviewer = new ReviewingTool(mind.reader(CONTEXT, Purpose.OBSERVE));
            var observation = report(OTHER, 1, 91, 11, 15, Finding.DETECTED);
            var key = Address.of(observation);
            assertEquals(Code.QUEUED, observer.observe(observation));
            assertEquals(Status.UNKNOWN, reviewer.review().lookup(key).status());
            var admitted = mind.drain();
            var revision = reviewer.review();
            assertEquals(1, revision.revision());
            var fact = revision.lookup(key).entry().orElseThrow();
            assertEquals(Kind.FACT, fact.kind());
            assertEquals(admitted.getFirst(), fact.evidence().orElseThrow());
            assertEquals(12, fact.acquiredAt());
            assertEquals(Set.of(Source.OTHER_SIGHT), fact.sources());
            assertEquals(List.of(fact), revision.in(HERE));
            assertTrue(mind.reader(CONTEXT, Purpose.INVESTIGATE).snapshot().entries().isEmpty());
            assertThrows(UnsupportedOperationException.class, revision.entries()::clear);
            assertThrows(UnsupportedOperationException.class, fact.sources()::clear);
            assertThrows(UnsupportedOperationException.class, revision.in(HERE)::clear);
            clock.now = 15;
            assertEquals(Status.STALE, reviewer.review().lookup(key).status());
            mind.drain();
            assertEquals(2, reviewer.review().revision());
            assertEquals(Status.STALE, reviewer.review().lookup(key).status());
            assertEquals(Status.KNOWN, revision.lookup(key).status());
            assertEquals(1, mind.knowledgeMetrics().expired());
        }
    }

    @Test void causalAndCoincidentReportsNeverMultiplySupportOrExtendATerm() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SIGHT, OTHER), true)) {
            var input = mind.publisher(SIGHT);
            var secondary = mind.publisher(OTHER);
            var first = report(SIGHT, 1, 55, 10, 15, Finding.DETECTED);
            assertEquals(Code.QUEUED, input.publish(first));
            assertEquals(Code.DUPLICATE, input.publish(first));
            secondary.publish(report(OTHER, 1, 55, 11, 30, Finding.DETECTED));
            secondary.publish(report(OTHER, 2, 0, 10, 31, Finding.DETECTED));
            assertEquals(3, mind.drain().size());
            var metrics = mind.knowledgeMetrics();
            assertEquals(3, metrics.evidence().admitted());
            assertEquals(1, metrics.evidence().rejected());
            assertEquals(1L, metrics.evidence().reasons().get(Code.DUPLICATE));
            assertEquals(2L, metrics.evidence().bySource().get(Source.OTHER_SIGHT));
            assertEquals(1, metrics.accepted());
            assertEquals(2, metrics.duplicates());
            assertEquals(1, metrics.causalKeys());
            var reader = mind.reader(CONTEXT, Purpose.OBSERVE);
            assertEquals(15, reader.snapshot().lookup(Address.of(first)).entry().orElseThrow().validity().end());
            clock.now = 15;
            mind.drain();
            assertTrue(reader.snapshot().entries().isEmpty());
            assertEquals(1, mind.knowledgeMetrics().causalKeys());
            clock.now++;
            input.publish(report(SIGHT, 2, 55, 10, 31, Finding.DETECTED));
            mind.drain();
            assertTrue(reader.snapshot().entries().isEmpty());
        }
    }

    @Test void lateCorrelationCannotCreateASecondFactOrOverruleSameBatchWithdrawal() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SIGHT, OTHER, SOUND), true)) {
            mind.publisher(SIGHT).publish(report(SIGHT, 1, 0, 10, 15, Finding.DETECTED));
            var other = mind.publisher(OTHER);
            other.publish(report(OTHER, 1, 71, 10, 20, Finding.DETECTED));
            other.publish(report(OTHER, 2, 71, 11, 20, Finding.DETECTED));
            new Sensor(mind, SOUND).emit(1, 10, 20);
            mind.drain(new Changes(0, Set.of(sound(10)), List.of(derive(sound(10).with(REGIONAL_SIGNAL), sound(10)))));
            assertEquals(1, mind.reader(CONTEXT, Purpose.OBSERVE).snapshot().entries().size());
            assertTrue(mind.reader(CONTEXT, Purpose.INVESTIGATE).snapshot().entries().isEmpty());
            assertEquals(2, mind.knowledgeMetrics().duplicates());
            assertEquals(1, mind.knowledgeMetrics().invalidated());
            assertEquals(1, mind.knowledgeMetrics().rejectedProposals());
        }
    }

    @Test void twoNonzeroAliasesStayCorrelatedEvenWhenTheStoreIsFull() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SIGHT, OTHER), true, new Limits(2, 2))) {
            var first = report(SIGHT, 1, 11, 10, 20, Finding.DETECTED);
            var key = Address.of(first);
            mind.publisher(SIGHT).publish(first);
            mind.publisher(OTHER).publish(report(OTHER, 1, 12, 10, 22, Finding.DETECTED));
            mind.publisher(OTHER).publish(report(OTHER, 2, 12, 11, 24, Finding.DETECTED));
            mind.drain(new Changes(0, Set.of(), List.of(derive(key.with(REGIONAL_SIGNAL), key))));
            assertEquals(1, mind.knowledgeMetrics().accepted());
            assertEquals(2, mind.knowledgeMetrics().causalKeys());
            assertEquals(2, mind.knowledgeMetrics().live());
            clock.now++;
            mind.publisher(OTHER).publish(report(OTHER, 3, 12, 10, 25, Finding.REFUTED));
            mind.drain();
            assertEquals(0, mind.knowledgeMetrics().live());
            assertEquals(1, mind.knowledgeMetrics().invalidated());
        }
    }

    @Test void contradictionsHideBothSidesAndRemainUnknownAfterOneSideExpires() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SIGHT, OTHER), true)) {
            var key = Address.of(report(SIGHT, 1, 1, 12, 30, Finding.DETECTED));
            mind.publisher(SIGHT).publish(report(SIGHT, 1, 1, 12, 30, Finding.DETECTED));
            var reader = mind.reader(CONTEXT, Purpose.OBSERVE);
            mind.drain(new Changes(0, Set.of(), List.of(derive(key.with(REGIONAL_SIGNAL), key))));
            assertEquals(2, reader.snapshot().entries().size());
            clock.now++;
            mind.publisher(OTHER).publish(report(OTHER, 1, 2, 12, 14, Finding.REFUTED));
            var rejected = mind.drain().getFirst();
            assertFalse(rejected.permits(CONTEXT, Purpose.OBSERVE, clock.now));
            assertEquals(Status.UNKNOWN, reader.snapshot().lookup(key).status());
            assertTrue(reader.snapshot().entries().isEmpty());
            assertEquals(1, mind.knowledgeMetrics().contradictions());
            assertEquals(1, mind.knowledgeMetrics().invalidated());
            clock.now = 14;
            var independent = report(OTHER, 2, 3, 14, 32, Finding.DETECTED);
            mind.publisher(OTHER).publish(independent);
            mind.drain();
            assertEquals(Status.UNKNOWN, reader.snapshot().lookup(key).status());
            assertEquals(Status.KNOWN, reader.snapshot().lookup(Address.of(independent)).status());
            assertEquals(1, mind.knowledgeMetrics().disputed());
        }
    }

    @Test void inheritedWindowAndTransitiveRevocationHoldAcrossThreeLevels() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            seed(mind);
            var reader = mind.reader(CONTEXT, Purpose.INVESTIGATE);
            var before = reader.snapshot();
            var prediction = sound(11).with(POSSIBLE_RECURRENCE);
            var candidate = before.lookup(prediction).entry().orElseThrow();
            assertEquals(Kind.HYPOTHESIS, candidate.kind());
            assertEquals(Evidence.Confidence.INDIRECT, candidate.confidence());
            assertEquals(List.of(sound(11).with(REPEATED_SIGNAL)), candidate.parents());
            assertEquals(3, candidate.depth());
            assertEquals(new Window(12, 20), candidate.validity());
            assertEquals(4, mind.knowledgeMetrics().derived());
            assertThrows(IllegalArgumentException.class, () -> derive(sound(12), prediction));
            clock.now++;
            mind.drain(new Changes(1, Set.of(sound(10)), List.of()));
            assertEquals(4, mind.knowledgeMetrics().invalidated());
            assertEquals(Set.of(sound(11), sound(11).with(REGIONAL_SIGNAL)), reader.snapshot().entries().keySet());
            assertEquals(Status.UNKNOWN, reader.snapshot().lookup(prediction).status());
            assertEquals(6, before.entries().size());
            clock.now++;
            new Sensor(mind, SOUND).emit(3, 10, 40);
            mind.drain();
            assertEquals(Status.UNKNOWN, reader.snapshot().lookup(sound(10)).status());
        }
    }

    @Test void expirationRetiresOnlyDependentKnowledge() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            seed(mind);
            clock.now = 20;
            mind.drain();
            var view = mind.reader(CONTEXT, Purpose.INVESTIGATE).snapshot();
            assertEquals(Status.STALE, view.lookup(sound(11).with(POSSIBLE_RECURRENCE)).status());
            assertEquals(Status.KNOWN, view.lookup(sound(11)).status());
            assertEquals(4, mind.knowledgeMetrics().expired());
            assertEquals(2, mind.knowledgeMetrics().live());
        }
    }

    @Test void cyclesMissingEvidenceAndUnsupportedPredictionsFailClosed() {
        var a = sound(10).with(REGIONAL_SIGNAL);
        var b = sound(10).with(REPEATED_SIGNAL);
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            new Sensor(mind, SOUND).emit(1, 10, 20);
            mind.drain(new Changes(0, Set.of(), List.of(derive(a, b), derive(b, a))));
            assertEquals(2, mind.knowledgeMetrics().rejectedProposals());
            clock.now++;
            mind.drain(new Changes(1, Set.of(), List.of(derive(a, a))));
            clock.now++;
            var foreign = new Address(CONTEXT, Claim.SOUND_AT, new Cell(0, 0, 1), 10, REGIONAL_SIGNAL);
            mind.drain(new Changes(2, Set.of(), List.of(derive(a, sound(11)),
                derive(foreign, sound(10)), derive(b.with(POSSIBLE_RECURRENCE), sound(10)))));
            assertEquals(6, mind.knowledgeMetrics().rejectedProposals());
            assertEquals(1, mind.knowledgeMetrics().live());
            assertEquals(0, mind.knowledgeMetrics().derived());
        }
    }

    @Test void staleRevisionCannotConsumeAnotherBatchOrInvalidateALaterView() {
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            var sensor = new Sensor(mind, SOUND);
            sensor.emit(1, 10, 20);
            assertThrows(IllegalArgumentException.class, () -> mind.drain(Changes.empty(1)));
            assertEquals(1, mind.pending());
            mind.drain();
            assertThrows(IllegalStateException.class, () -> mind.drain(new Changes(1, Set.of(sound(10)), List.of())));
            assertTrue(mind.drain().isEmpty());
            assertEquals(1, mind.knowledgeMetrics().revision());
            assertEquals(1, mind.knowledgeMetrics().live());
        }
    }

    @Test void preflightUsesTheCurrentRevisionAndCanonicalSupport() {
        clock.now = 1201;
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), true)) {
            new Sensor(mind, SOUND).emit(31, 1200, 1600);
            var evidence = mind.drain().getFirst();
            var example = request(evidence);
            mind.tools().registerSimulation(new Probe());
            clock.now = 1210;
            var intent = new Intent(V1, 2, Stimulus.admitted(evidence), 1, example.intent().goal(),
                Capability.INVESTIGATE_SAMPLE, 1290);
            var current = new ActionRequest(V1, 42, intent, 1, example.window(), new Arguments.Investigate(evidence, 80));
            assertEquals(Optional.of(Capability.Refusal.STALE), mind.validate(example));
            assertTrue(mind.validate(current).isEmpty());
            mind.drain(new Changes(1, Set.of(Address.of(evidence.report())), List.of()));
            var retry = new Intent(V1, 2, Stimulus.admitted(evidence), 2, intent.goal(), intent.candidate(), 1290);
            assertEquals(Optional.of(Capability.Refusal.STALE), mind.validate(
                new ActionRequest(V1, 43, retry, 1, current.window(), current.arguments())));
        }
    }
}
