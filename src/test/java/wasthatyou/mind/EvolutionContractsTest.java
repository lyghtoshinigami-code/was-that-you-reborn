package wasthatyou.mind;

import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.evolution.Experience.*;
import wasthatyou.mind.evolution.KnowledgeViews;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Claim;
import wasthatyou.mind.ports.Advisor;
import wasthatyou.mind.ports.Advisor.Reason;
import wasthatyou.mind.ports.Advisor.Reply;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Execution;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class EvolutionContractsTest {
    @Test void confirmationRequiresIndependentObservationInRegionAndAdequateCoverage() {
        var clock = new Clock(1201);
        try (var mind = new MindSession(SCOPE, clock, Set.of(SOUND), false)) {
            var sensor = new Sensor(mind, SOUND);
            sensor.emit(31, 1200, 1600);
            var first = mind.drain().getFirst();
            var prediction = new Hypothesis(V1, 1, CONTEXT, Claim.SOUND_AT, first.report().cell(),
                new Window(1210, 1270), Coverage.COMPLETE, Set.of(first));
            var receipt = new Execution.Accepted(V1, request(first), 1210, 8);
            var result = new Execution.Result(V1, receipt, 1241,
                new Execution.Success(Capability.Effect.ARRIVAL), 3, Set.of());
            var episode = new Episode(V1, prediction, Set.of(Capability.INVESTIGATE_SAMPLE), result);

            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.COMPLETE, Verdict.CONFIRMED, Set.of()));
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.COMPLETE, Verdict.CONFIRMED, Set.of(first)));
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1269, Coverage.COMPLETE, Verdict.REFUTED, Set.of()));
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.PARTIAL, Verdict.REFUTED, Set.of()));
            assertEquals(Verdict.INCONCLUSIVE,
                new Reflection(V1, episode, 1270, Coverage.PARTIAL, Verdict.INCONCLUSIVE, Set.of()).verdict());
            clock.now = 1242;
            sensor.emit(32, 1242, 1300);
            sensor.input().apply(new Observation(V1, SOUND, 33, new Window(1242, 1300), new Cell(0, 0, 0)));
            var next = mind.drain();
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.COMPLETE, Verdict.CONFIRMED, Set.of(next.getLast())));
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.PARTIAL, Verdict.CONFIRMED, Set.of(next.getFirst())));
            assertThrows(IllegalArgumentException.class, () ->
                new Reflection(V1, episode, 1270, Coverage.COMPLETE, Verdict.REFUTED, Set.of(next.getFirst())));
            assertEquals(Verdict.CONFIRMED,
                new Reflection(V1, episode, 1270, Coverage.COMPLETE, Verdict.CONFIRMED, Set.of(next.getFirst())).verdict());
        }
    }

    @Test void futureViewsCannotInventCountsOrMoveSpatialEvidence() {
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeViews.Competence(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeViews.Competence(1, 2, 3));
        assertThrows(IllegalArgumentException.class, () ->
            new KnowledgeViews.SpatialObservation(new Cell(1, 1, 1), admit(SOUND)));
        assertThrows(IllegalArgumentException.class, () ->
            new KnowledgeViews.BehaviorChange(Capability.ORBIT, Capability.ECHO, 1, 2));
    }

    @Test void unsolicitedExpiredOrForeignAdviceDoesNotMatchAnOpenQuery() {
        var query = new Advisor.Query(V1, 8, 4, 12, 18, Advisor.Kind.RANK_CANDIDATES, Set.of(1L, 2L),
            Set.of(17L), Set.of(Claim.SOUND_AT), new Window(1210, 1220));
        var reply = new Reply(V1, 8, 4, 12, 18, 2, Reason.RECENT_SIGNAL, Set.of(17L));
        assertTrue(reply.matches(query, 1219));
        assertFalse(reply.matches(query, 1220));
        assertFalse(reply.matches(query, 1209));
        for (var invalid : Set.of(
                new Reply(V1, 9, 4, 12, 18, 2, Reason.UNKNOWN, Set.of(17L)),
                new Reply(V1, 8, 5, 12, 18, 2, Reason.UNKNOWN, Set.of(17L)),
                new Reply(V1, 8, 4, 13, 18, 2, Reason.UNKNOWN, Set.of(17L)),
                new Reply(V1, 8, 4, 12, 19, 2, Reason.UNKNOWN, Set.of(17L)),
                new Reply(V1, 8, 4, 12, 18, 3, Reason.UNKNOWN, Set.of(17L)),
                new Reply(V1, 8, 4, 12, 18, 2, Reason.UNKNOWN, Set.of(16L)))) {
            assertFalse(invalid.matches(query, 1211));
        }
        assertThrows(IllegalArgumentException.class, () -> new Advisor.Query(V1, 1, 4, 12, 18,
            query.kind(), Set.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L), query.basis(), Set.of(), query.window()));
        assertThrows(IllegalArgumentException.class, () -> new Advisor.Query(V1, 1, 4, 12, 18,
            query.kind(), query.options(), query.basis(), Set.of(), new Window(1210, 1221)));
    }
}
