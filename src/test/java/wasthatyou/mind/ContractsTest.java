package wasthatyou.mind;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.perception.Stimulus;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Arguments;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Execution;
import wasthatyou.mind.tools.Intent;
import wasthatyou.mind.tools.Tool;
import wasthatyou.mind.tools.ToolPort.Manifest;
import wasthatyou.mind.tools.ToolPort.Snapshot;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;
import static wasthatyou.mind.tools.Capability.INVESTIGATE_SAMPLE;

class ContractsTest {
    @Test void versionFieldsAndManifestOwnershipAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> new Version(2, 0));
        assertThrows(IllegalArgumentException.class, () -> new Version(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new Version(1, -1));
        assertThrows(NullPointerException.class, () -> new Manifest(null, Tool.PURSUER, 1, Set.of(INVESTIGATE_SAMPLE)));
        assertThrows(IllegalArgumentException.class, () -> new Manifest(V1, Tool.PURSUER, 1, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Manifest(V1, Tool.PURSUER, 1, Set.of(Capability.ECHO)));
        var input = new HashSet<>(Set.of(INVESTIGATE_SAMPLE));
        var manifest = new Manifest(new Version(1, 2), Tool.PURSUER, 1, input);
        input.clear();
        assertEquals(Set.of(INVESTIGATE_SAMPLE), manifest.capabilities());
        assertThrows(UnsupportedOperationException.class, manifest.capabilities()::clear);
    }

    @Test void catalogIsDescriptiveAndGameHasNoBindings() {
        var scope = new Context.Session(SCOPE.identity(), SCOPE.token(), 4, Context.Environment.GAME);
        var context = new Context(scope, CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
        var source = new Origin(context, Source.PURSUER_SOUND);
        assertThrows(IllegalArgumentException.class, () -> new MindSession(scope, () -> 0, Set.of(source), true));
        try (var mind = new MindSession(scope, () -> 0, Set.of(), true)) {
            var registry = mind.tools();
            assertThrows(IllegalStateException.class, () -> registry.registerSimulation(new Probe()));
            var names = new HashSet<String>();
            var tools = new HashSet<Tool>();
            for (var entry : registry.catalog()) {
                assertTrue(names.add(entry.id));
                tools.add(entry.tool);
                assertFalse(entry.tool.responsibility.isBlank());
                assertFalse(entry.constraints.isEmpty());
                assertFalse(entry.failures().isEmpty());
                assertTrue(entry.refusals().contains(Refusal.NOT_INTEGRATED));
                assertTrue(entry.cancelOn().contains(Capability.Stop.AUTHORITY_REVOKED));
                var state = registry.inspect(context, entry);
                assertEquals(0, state.revision());
                assertEquals(Refusal.NOT_INTEGRATED, state.refusal().orElseThrow());
            }
            assertEquals(Set.of(Tool.values()), tools);
            assertTrue(names.containsAll(Set.of("voice.echo", "voice.copy", "voice.compose", "voice.speak",
                "dialogue.turn", "pursuer.investigate_sample", "other_presence.observe_sector",
                "night_stalker.orbit", "dead_silence.request_window", "darkness.review_transition")));
            assertTrue(mind.drain().isEmpty());
        }
    }

    @Test void registryRejectsDuplicatesAndNeverDispatches() {
        var probe = new Probe();
        var request = request(admit(SOUND));
        var clock = new Clock(1210);
        var mind = new MindSession(SCOPE, clock, Set.of(), true);
        var registry = mind.tools();
        assertEquals(Optional.of(Refusal.NOT_INTEGRATED), registry.validate(request, 18));
        registry.registerSimulation(probe);
        assertThrows(IllegalArgumentException.class, () -> registry.registerSimulation(new Probe()));
        assertTrue(registry.validate(request, 18).isEmpty());
        assertEquals(1, probe.validations);
        probe.refusal = Optional.of(Refusal.BUSY);
        assertEquals(probe.refusal, registry.validate(request, 18));
        probe.refusal = Optional.empty();
        probe.offset = -1;
        assertEquals(Optional.of(Refusal.STALE), registry.validate(request, 18));
        probe.offset = 0;
        assertEquals(Optional.of(Refusal.STALE), registry.validate(request, 19));
        var revised = new ActionRequest(V1, 43, request.intent(), 2, request.window(), request.arguments());
        assertEquals(Optional.of(Refusal.WRONG_REVISION), registry.validate(revised, 18));
        var night = new Context(SCOPE, CONTEXT.dimension(), 3, Context.Mode.NIGHT_PATROL);
        assertEquals(Optional.of(Refusal.DENIED), registry.inspect(night, INVESTIGATE_SAMPLE).refusal());
        assertEquals(1, probe.validations);
        probe.veto = Optional.of(Refusal.NO_ROUTE);
        assertEquals(probe.veto, registry.validate(request, 18));
        clock.now = 1290;
        assertEquals(Optional.of(Refusal.STALE), registry.validate(request, 18));
        assertEquals(0, probe.submits);
        mind.close();
        assertThrows(IllegalStateException.class, () -> registry.inspect(CONTEXT, INVESTIGATE_SAMPLE));
    }

    @Test void aDifferentManifestOrContextCannotReportReady() {
        var foreign = new Context(session(1, 8, 4), CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
        assertThrows(IllegalArgumentException.class, () ->
            new Snapshot(V1, CONTEXT, 1210, 0, INVESTIGATE_SAMPLE, Optional.empty()));
        try (var mind = new MindSession(SCOPE, () -> 1210, Set.of(), true)) {
            var probe = new Probe();
            var registry = mind.tools();
            registry.registerSimulation(probe);
            probe.override = new Snapshot(V1, foreign, 1210, 1, INVESTIGATE_SAMPLE, Optional.empty());
            assertEquals(Optional.of(Refusal.INVALID_SCOPE), registry.validate(request(admit(SOUND)), 18));
            probe.override = new Snapshot(V1, CONTEXT, 1210, 2, INVESTIGATE_SAMPLE, Optional.empty());
            assertEquals(Optional.of(Refusal.WRONG_REVISION), registry.validate(request(admit(SOUND)), 18));
            probe.override = new Snapshot(V1, CONTEXT, 1210, 1, Capability.ORBIT, Optional.empty());
            assertEquals(Optional.of(Refusal.UNSUPPORTED), registry.validate(request(admit(SOUND)), 18));
            assertEquals(0, probe.validations);
            assertEquals(0, probe.submits);
        }
    }

    @Test void forbiddenCapabilitiesCannotBeRegisteredEvenBySimulations() {
        try (var mind = new MindSession(SCOPE, () -> 0, Set.of(), false)) {
            for (var capability : Set.of(Capability.ECHO, Capability.COPY, Capability.COMPOSE, Capability.TURN,
                    Capability.SPEAK, Capability.INTERACT, Capability.INSPECT)) {
                var probe = new Probe();
                probe.manifest = new Manifest(V1, capability.tool, 1, Set.of(capability));
                assertThrows(IllegalArgumentException.class, () -> mind.tools().registerSimulation(probe));
                assertFalse(mind.tools().inspect(CONTEXT, capability).ready());
            }
        }
    }

    @Test void wrongArgumentsOrPremisesCannotBeSubstituted() {
        var sample = admit(SOUND);
        var intent = intent(sample);
        var window = new Window(1210, 1290);
        assertThrows(IllegalArgumentException.class, () -> new Arguments.Investigate(sample, 81));
        assertThrows(IllegalArgumentException.class, () ->
            new ActionRequest(V1, 1, intent, 1, window, new Arguments.CurrentContext()));
        assertThrows(IllegalArgumentException.class, () ->
            new ActionRequest(V1, 1, intent, 1, window, new Arguments.Investigate(sample, 79)));
        assertThrows(IllegalArgumentException.class, () ->
            new ActionRequest(V1, 1, intent, 1, new Window(1211, 1291), new Arguments.Investigate(sample, 80)));
        assertThrows(IllegalArgumentException.class, () ->
            new Intent(V1, 1, intent.trigger(), 0, intent.goal(), Capability.ORBIT, 1290));
        assertThrows(IllegalArgumentException.class, () ->
            new Stimulus(V1, CONTEXT, 1, Stimulus.Kind.ACTION_FINISHED, 1, window, 3));
        var sight = admit(new Origin(CONTEXT, Source.PURSUER_SIGHT));
        assertThrows(IllegalArgumentException.class, () -> request(sight));
        var elsewhere = new Context(session(1, 8, 4), CONTEXT.dimension(), 3, Context.Mode.ORDINARY);
        var foreign = admit(new Origin(elsewhere, Source.PURSUER_SOUND));
        assertEquals(sample.id(), foreign.id());
        assertThrows(IllegalArgumentException.class, () ->
            new ActionRequest(V1, 1, intent, 1, window, new Arguments.Investigate(foreign, 80)));
        try (var mind = new MindSession(SCOPE, () -> 1210, Set.of(), true)) {
            mind.tools().registerSimulation(new Probe());
            assertEquals(Optional.of(Refusal.INVALID_SCOPE), mind.tools().validate(request(foreign), 18));
        }
    }

    @Test void resultsAreBoundToAcceptedRequestsAndCannotClaimArbitraryEffects() {
        var request = request(admit(SOUND));
        var accepted = new Execution.Accepted(V1, request, 1210, 8);
        var success = new Execution.Success(Capability.Effect.ARRIVAL);
        var arrival = new Execution.ObservationRef(91, Capability.Output.ARRIVAL);
        var result = new Execution.Result(V1, accepted, 1241, success, 3, Set.of(arrival));
        assertEquals(31, result.ticks());
        assertThrows(IllegalArgumentException.class, () -> new Execution.Accepted(V1, request, 1290, 9));
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1290, success, 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1210, success, 2, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1241,
            new Execution.Success(Capability.Effect.PLAYED), 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1241, success, 0,
            Set.of(new Execution.ObservationRef(3, Capability.Output.OBSERVED_CHANGE))));
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1241, success, 0,
            Set.of(arrival, new Execution.ObservationRef(91, Capability.Output.OBSERVED_OBSTRUCTION))));
        var timeout = new Execution.Interrupted(Capability.Stop.DEADLINE);
        assertThrows(IllegalArgumentException.class, () -> new Execution.Result(V1, accepted, 1211, timeout, 0, Set.of()));
        assertEquals(timeout, new Execution.Result(V1, accepted, 1290, timeout, 0, Set.of()).outcome());
    }
}
