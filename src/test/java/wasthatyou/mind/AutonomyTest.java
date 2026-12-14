package wasthatyou.mind;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.foundation.SoundObserver.Sample;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.Episode.*;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.reasoning.NaturalContext;
import wasthatyou.mind.reasoning.Reflection;
import wasthatyou.mind.reasoning.ShadowPlanner;
import wasthatyou.mind.tools.Manifestation;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;

class AutonomyTest {
    private static final String WORLD = "minecraft:overworld";
    private static final String OTHER = "minecraft:the_nether";
    private static final Cell REGION = new Cell(4, 8, -9);
    private static final Sample HERE = new Sample(WORLD, REGION);
    private static final Sample THERE = new Sample(WORLD, new Cell(8, 9, 7));
    private static final Context.Session SESSION = new Context.Session(SCOPE.identity(), SCOPE.token(),
        1, Context.Environment.OBSERVER);
    private final RegionalMemory memory = new RegionalMemory(SCOPE.identity());

    private SoundObserver open() { return new SoundObserver(SESSION, Set.of(WORLD, OTHER), memory); }

    private static void after(SoundObserver observer, int gap, Sample... reports) {
        for (int i = 1; i < gap; i++) observer.tick(List.of());
        observer.tick(List.of(reports));
    }

    @Test void newRegionFormsAnExpiringIntentionWithNoBodyOrCommand() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            var frame = observer.evaluation().orElseThrow();
            var goal = frame.selected();
            assertEquals(Motive.CURIOSITY, goal.motive());
            assertEquals(Strategy.EXPLORE, goal.strategy());
            assertEquals(Confidence.DIRECT, goal.confidence());
            assertEquals(1, goal.evidence());
            assertEquals(201, goal.deadline());
            assertTrue(goal.requirements().contains(ShadowPlanner.Requirement.INDEPENDENT_FOLLOW_UP));
            assertTrue(goal.abandonment().contains(ShadowPlanner.Stop.LOST_COVERAGE));
            assertEquals(ShadowPlanner.Completion.COMPARE_SIGNAL, goal.completion());
            assertTrue(frame.alternatives().stream().anyMatch(a -> a.intention().motive() == Motive.PRESERVATION));
            assertEquals(1, frame.alternatives().stream()
                .filter(a -> a.disposition() == ShadowPlanner.Disposition.SELECTED).count());
            assertEquals("UNAVAILABLE", frame.executionGate().name());
            assertEquals(0, memory.episodes().size());
        }
        assertTrue(memory.episodes().pending().isEmpty());
    }

    @Test void voluntaryInactivityPreventsReusingWitnessesAsNewExperiments() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            after(observer, 10, HERE);
            var busy = observer.evaluation().orElseThrow();
            assertEquals(Strategy.REMAIN_IDLE, busy.selected().strategy());
            assertEquals(ShadowPlanner.Reason.CONTINUE_TRIAL, busy.selected().reason());
            assertTrue(busy.forecast().isEmpty());
            after(observer, 30, HERE);
            assertEquals(ShadowPlanner.Reason.NO_NEW_WITNESS, observer.evaluation().orElseThrow().selected().reason());
            assertEquals(Verdict.SUPPORTED, memory.episodes().latest().orElseThrow().verdict());
            assertTrue(memory.episodes().pending().isEmpty());
            after(observer, 10, HERE);
            assertEquals(Strategy.REVISIT, observer.evaluation().orElseThrow().selected().strategy());
            assertTrue(observer.evaluation().orElseThrow().alternatives().stream()
                .anyMatch(a -> a.intention().motive() == Motive.FAMILIARITY));
        }
    }

    @Test void aCounterexampleChangesTheNextPredictionAndReflectionIsReproducible() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            after(observer, 40, THERE);
            var negative = memory.episodes().latest().orElseThrow();
            assertEquals(Forecast.SAME_REGION, negative.expected());
            assertEquals(Episode.Observation.DIFFERENT_REGION, negative.observed());
            assertEquals(Belief.SHIFT_POSSIBLE, negative.belief());
            assertEquals(Verdict.REFUTED, negative.verdict());
            assertEquals(Reflection.Advice.WEAKEN_PREDICTION, Reflection.review(negative));
            after(observer, 10, HERE);
            var adapted = observer.evaluation().orElseThrow();
            assertEquals(Motive.ADAPTATION, adapted.selected().motive());
            assertEquals(Forecast.DIFFERENT_REGION, adapted.forecast().orElseThrow());
            after(observer, 40, THERE);
            assertEquals(Reflection.Advice.RETAIN_SUPPORT, Reflection.review(memory.episodes().latest().orElseThrow()));
            var results = Reflection.summarize(memory.episodes().snapshot());
            assertEquals(1, results.get(Strategy.EXPLORE).refuted());
            assertEquals(1, results.get(Strategy.TEST_ALTERNATIVE).supported());
        }
    }

    @Test void silenceAndAnotherDimensionAreNotNegativeEvidence() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            after(observer, 40, new Sample(OTHER, REGION));
            assertTrue(memory.episodes().pending().isPresent());
            after(observer, 160);
            var last = memory.episodes().latest().orElseThrow();
            assertEquals(Episode.Observation.EXPIRED, last.observed());
            assertEquals(Verdict.INCONCLUSIVE, last.verdict());
            assertEquals(Reflection.Advice.REQUIRE_NEW_EVIDENCE, Reflection.review(last));
            assertEquals(0, memory.episodes().pattern(WORLD, REGION, Ambience.UNKNOWN).verified());
            assertEquals(2, observer.summary().reviews());
        }
    }

    @Test void mixedBatchAndCaptureLossCannotBeTurnedIntoLearning() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            after(observer, 40, HERE, THERE);
            assertEquals(Episode.Observation.AMBIGUOUS, memory.episodes().latest().orElseThrow().observed());
            after(observer, 10, HERE);
            observer.tick(List.of(), true);
            assertEquals(Episode.Observation.LOST_COVERAGE, memory.episodes().latest().orElseThrow().observed());
            for (int i = 0; i < 8; i++) observer.tick(List.of());
            observer.tick(Collections.nCopies(32, HERE));
            assertEquals(Strategy.HOLD_BACK, observer.evaluation().orElseThrow().selected().strategy());
            assertEquals(0, memory.episodes().pattern(WORLD, REGION, Ambience.UNKNOWN).verified());
        }
    }

    @Test void newSkyConditionsCancelComparisonAndMotivateUnderstanding() {
        var day = new Sample(WORLD, REGION, new Ambience(Ambience.Cycle.DAY, Ambience.Sky.BRIGHT));
        var night = new Sample(WORLD, REGION, new Ambience(Ambience.Cycle.NIGHT, Ambience.Sky.DIM));
        try (var observer = open()) {
            observer.tick(List.of(day));
            after(observer, 10, night);
            assertEquals(Episode.Observation.CONTEXT_CHANGED, memory.episodes().latest().orElseThrow().observed());
            after(observer, 10, night);
            var latest = observer.evaluation().orElseThrow();
            assertEquals(Motive.UNDERSTANDING, latest.selected().motive());
            assertTrue(latest.context().has(NaturalContext.Signal.NIGHT));
            assertTrue(latest.context().has(NaturalContext.Signal.WORLD_CHANGE));
            assertFalse(latest.context().has(NaturalContext.Signal.SKY_CHANGE));
            assertFalse(NaturalContext.Facet.VANILLA_PROGRESSION.supported);
            assertFalse(NaturalContext.Facet.BLOCK_LIGHT.supported);
        }
    }

    @Test void contradictionsRetractTheExactClosedOutcomeAndItsLearningContribution() {
        var clock = new Clock(1);
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            session.attachHistory(memory);
            session.publisher(SOUND).publish(observation(SOUND, 1, 1, 401));
            var initial = session.drain().getFirst();
            assertFalse(session.startTrial(initial, Strategy.EXPLORE, Forecast.SAME_REGION, Confidence.CORROBORATED));
            assertFalse(session.startTrial(initial, Strategy.EXPLORE, Forecast.DIFFERENT_REGION, Confidence.DIRECT));
            assertTrue(session.startTrial(initial, Strategy.EXPLORE, Forecast.SAME_REGION, Confidence.DIRECT));
            clock.now = 45;
            var confirmation = observation(SOUND, 2, 45, 445);
            session.publisher(SOUND).publish(confirmation);
            session.drain();
            var prior = memory.snapshot();
            assertEquals(Verdict.SUPPORTED, prior.episodes().getFirst().verdict());
            clock.now++;
            session.publisher(SOUND).publish(new Observation(Version.V1, SOUND, 3,
                new Window(45, 445), confirmation.cell(), 0, Observation.Finding.REFUTED));
            session.drain();
            var invalid = memory.episodes().latest().orElseThrow();
            assertEquals(Episode.Observation.INVALIDATED, invalid.observed());
            assertEquals(Reflection.Advice.RETRACT_SUPPORT, Reflection.review(invalid));
            assertEquals(0, Reflection.summarize(memory.episodes().snapshot()).get(Strategy.EXPLORE).verified());
            assertEquals(1, Reflection.summarize(prior.episodes()).get(Strategy.EXPLORE).verified());
        }
    }

    @Test void plansRejectForeignAndNonCanonicalEvidenceAndNeverSpawnExecutors() {
        try (var session = new MindSession(SESSION, () -> 1, Set.of(), false)) {
            session.attachHistory(memory);
            session.drain();
            assertFalse(session.startTrial(admit(SOUND), Strategy.EXPLORE, Forecast.SAME_REGION, Confidence.DIRECT));
            var focus = new Context(SESSION, WORLD, 1, Context.Mode.ORDINARY);
            for (var form : Manifestation.values()) {
                var contracts = form.describe(focus, session.tools());
                assertTrue(contracts.stream().noneMatch(Manifestation.Availability::available));
                assertTrue(contracts.stream().allMatch(c -> !c.requirements().isEmpty()));
            }
            assertThrows(IllegalStateException.class, session::simulation);
            assertEquals(0, memory.episodes().size());
        }
    }

    @Test void elapsedTimeAloneCannotRebuildEvidenceOrRetainLearningForever() {
        var clock = new Clock(1);
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            session.attachHistory(memory);
            session.publisher(SOUND).publish(observation(SOUND, 1, 1, 401));
            assertTrue(session.startTrial(session.drain().getFirst(), Strategy.EXPLORE, Forecast.SAME_REGION, Confidence.DIRECT));
            clock.now = 41;
            session.publisher(SOUND).publish(observation(SOUND, 2, 41, 441));
            session.drain();
            assertEquals(1, memory.episodes().size());
            clock.now += 168_000;
            session.drain();
            assertEquals(0, memory.episodes().size());
            assertEquals(0, memory.active());
        }
    }

    @Test void repeatedSupportChangesWhatMeritsAttentionAndContradictionsInviteRetesting() {
        try (var observer = open()) {
            observer.tick(List.of(HERE));
            after(observer, 40, HERE);
            after(observer, 10, HERE);
            assertEquals(Strategy.REVISIT, observer.evaluation().orElseThrow().selected().strategy());
            after(observer, 40, HERE);
            after(observer, 10, HERE);
            var known = observer.evaluation().orElseThrow();
            assertEquals(Strategy.WATCH_FAMILIAR, known.selected().strategy());
            assertEquals(Confidence.CORROBORATED, known.selected().confidence());
            after(observer, 40, THERE);
            after(observer, 10, HERE);
            var disputed = observer.evaluation().orElseThrow();
            assertEquals(Strategy.TEST_RECURRENCE, disputed.selected().strategy());
            assertEquals(ShadowPlanner.Reason.COMPETING_OUTCOMES, disputed.selected().reason());
            assertTrue(disputed.alternatives().stream().anyMatch(a -> a.intention().strategy() == Strategy.TEST_ALTERNATIVE
                && a.disposition() == ShadowPlanner.Disposition.LESS_SUPPORT));
            assertEquals(2, disputed.context().prior().same());
            assertEquals(1, disputed.context().prior().different());
        }
    }

    @Test void oneHundredEquivalentRunsRestoreOnlyClosedTrialsAndMakeTheSameChoice() {
        ShadowPlanner.Evaluation baseline = null;
        for (int i = 0; i < 100; i++) {
            var archive = new RegionalMemory(SESSION.identity());
            try (var observer = new SoundObserver(SESSION, Set.of(WORLD), archive)) {
                observer.tick(List.of(HERE));
                after(observer, 40, THERE);
                after(observer, 10, HERE);
                assertTrue(archive.episodes().pending().isPresent());
            }
            var restored = new RegionalMemory(archive.snapshot());
            var scope = new Context.Session(SESSION.identity(), SESSION.token(), i + 2, Context.Environment.OBSERVER);
            try (var observer = new SoundObserver(scope, Set.of(WORLD), restored)) {
                assertTrue(restored.episodes().pending().isEmpty());
                assertTrue(observer.evaluation().isEmpty());
                observer.tick(List.of(HERE));
                var evaluation = observer.evaluation().orElseThrow();
                assertEquals(Strategy.TEST_ALTERNATIVE, evaluation.selected().strategy());
                if (baseline == null) baseline = evaluation;
                assertEquals(baseline, evaluation);
                after(observer, 40, THERE);
                assertEquals(2, restored.episodes().size());
                assertEquals(Verdict.SUPPORTED, restored.episodes().latest().orElseThrow().verdict());
            }
        }
    }

    @Test void lossOfContextIsNotEvidenceOfUnchangedConditions() {
        var day = new Sample(WORLD, REGION, new Ambience(Ambience.Cycle.DAY, Ambience.Sky.DIM));
        try (var observer = open()) {
            observer.tick(List.of(day));
            after(observer, 40, HERE);
            assertEquals(Episode.Observation.LOST_COVERAGE, memory.episodes().latest().orElseThrow().observed());
            assertEquals(0, memory.episodes().pattern(WORLD, REGION, day.ambience()).verified());
        }
    }

    @Test void conflictingSkyAnnotationsForOneOccurrenceCannotSupportEitherInterpretation() {
        var day = new Sample(WORLD, REGION, new Ambience(Ambience.Cycle.DAY, Ambience.Sky.BRIGHT));
        var night = new Sample(WORLD, REGION, new Ambience(Ambience.Cycle.NIGHT, Ambience.Sky.DIM));
        try (var observer = open()) {
            observer.tick(List.of(day));
            after(observer, 40, day, night);
            assertEquals(1, observer.summary().knowledge().contradictions());
            assertEquals(Episode.Observation.LOST_COVERAGE, memory.episodes().latest().orElseThrow().observed());
            assertEquals(0, memory.active());
        }
    }

    @Test void deferredReviewCannotTurnABackloggedBatchIntoAFreshPremise() {
        try (var observer = open()) {
            observer.tick(Collections.nCopies(32, HERE));
            assertEquals(Strategy.HOLD_BACK, observer.evaluation().orElseThrow().selected().strategy());
            after(observer, 10);
            assertEquals(ShadowPlanner.Reason.NO_NEW_WITNESS, observer.evaluation().orElseThrow().selected().reason());
            assertTrue(memory.episodes().pending().isEmpty());
            after(observer, 10, HERE);
            assertTrue(memory.episodes().pending().isPresent());
        }
    }

    @Test void causalReplayCannotConfirmAndAWithdrawnBasisAbortsTheTrial() {
        var clock = new Clock(1);
        try (var session = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            session.attachHistory(memory);
            session.publisher(SOUND).publish(new Observation(Version.V1, SOUND, 1,
                new Window(1, 401), REGION, 83, Observation.Finding.DETECTED));
            var first = session.drain().getFirst();
            assertTrue(session.startTrial(first, Strategy.EXPLORE, Forecast.SAME_REGION, Confidence.DIRECT));
            clock.now = 41;
            session.publisher(SOUND).publish(new Observation(Version.V1, SOUND, 2,
                new Window(41, 441), REGION, 83, Observation.Finding.DETECTED));
            session.drain();
            assertTrue(memory.episodes().pending().isPresent());
            clock.now++;
            session.publisher(SOUND).publish(new Observation(Version.V1, SOUND, 3,
                new Window(1, 401), REGION, 83, Observation.Finding.REFUTED));
            session.drain();
            assertTrue(memory.episodes().pending().isEmpty());
            assertEquals(Episode.Observation.INVALIDATED, memory.episodes().latest().orElseThrow().observed());
        }
    }

    @Test void restoredCounterexamplesDoNotTransferToNewLightingOrDimensions() {
        var bright = new Ambience(Ambience.Cycle.DAY, Ambience.Sky.BRIGHT);
        var dim = new Ambience(Ambience.Cycle.DAY, Ambience.Sky.DIM);
        try (var observer = open()) {
            observer.tick(List.of(new Sample(WORLD, REGION, bright)));
            after(observer, 40, new Sample(WORLD, THERE.cell(), bright));
        }
        var restored = new RegionalMemory(memory.snapshot());
        assertEquals(1, restored.episodes().pattern(WORLD, REGION, bright).different());
        assertEquals(0, restored.episodes().pattern(OTHER, REGION, bright).verified());
        assertEquals(0, restored.episodes().pattern(WORLD, REGION, dim).verified());
        try (var observer = new SoundObserver(SESSION, Set.of(WORLD), restored)) {
            observer.tick(List.of(new Sample(WORLD, REGION, dim)));
            var frame = observer.evaluation().orElseThrow();
            assertTrue(frame.context().has(NaturalContext.Signal.WORLD_CHANGE));
            assertEquals(Strategy.EXPLAIN_CHANGE, frame.selected().strategy());
            assertFalse(frame.alternatives().stream().anyMatch(a -> a.intention().strategy() == Strategy.TEST_ALTERNATIVE));
        }
    }
}
