package wasthatyou.mind;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Stimulus;
import wasthatyou.mind.tools.*;
import wasthatyou.mind.tools.Capability.*;
import wasthatyou.mind.tools.ToolPort.Manifest;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;
import static wasthatyou.mind.domain.Version.V1;

class ExtensionTest {
    record Check(int transition) implements Arguments {
        Check {
            if (transition <= 0) throw new IllegalArgumentException();
        }
    }

    private static Capability describe(Tool tool, String name) {
        return Capability.define(new Version(1, 1), tool, name, Check.class, Resource.READ_ONLY,
            Effect.REVIEWED, Set.of(Constraint.LOCAL_TRANSITION), Set.of(), Set.of(Mode.ORDINARY));
    }

    private final Tool tool = Tool.named("test", "weather", "Review a synthetic transition");
    private final Capability check = describe(tool, "check");
    private final Manifest module = new Manifest(V1, tool, 3, Set.of(check));

    static class Adapter implements ToolPort {
        private final Manifest manifest;
        Runnable onSnapshot = () -> {};
        boolean failValidation;

        Adapter(Manifest manifest) { this.manifest = manifest; }
        @Override public Manifest describe() { return manifest; }
        @Override public Snapshot snapshot(wasthatyou.mind.domain.Context context, Capability capability, long tick) {
            onSnapshot.run();
            return new Snapshot(new Version(1, 2), context, tick, manifest.revision(), capability, Optional.empty());
        }
        @Override public Optional<Refusal> validate(ActionRequest request, long tick) {
            if (failValidation) throw new IllegalStateException("private_sentinel");
            assertEquals(new Check(1), request.arguments());
            return Optional.empty();
        }
        @Override public Execution.Receipt submit(ActionRequest request) { throw new AssertionError(); }
        @Override public void cancel(Execution.Cancellation cancellation) { throw new AssertionError(); }
        @Override public List<Execution.Result> drain() { throw new AssertionError(); }
    }

    private ActionRequest example() {
        var window = new Window(1, 2);
        var cause = new Stimulus(V1, CONTEXT, 1, Stimulus.Kind.CONTEXT_CHANGED, 1, window, 0);
        var intent = new Intent(V1, 1, cause, 0, new Intent.Goal(1, Effect.REVIEWED), check, 2);
        return new ActionRequest(V1, 1, intent, 3, window, new Check(1));
    }

    @Test void typedExtensionHasASeparateDeclarationAndBinding() {
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(), true)) {
            var registry = mind.tools();
            ToolKnowledge view = registry;
            assertEquals(14, view.catalog().size());
            assertEquals(14, view.catalog().stream().map(c -> c.key).distinct().count());
            assertEquals("wty:voice.echo", Capability.ECHO.key.toString());
            assertThrows(IllegalArgumentException.class, () -> registry.registerSimulation(new Adapter(module)));
            registry.declare(module);
            assertEquals(15, view.catalog().size());
            assertSame(check, view.find(new Identifier("test", "weather.check")).orElseThrow());
            assertEquals(Optional.of(Refusal.NOT_INTEGRATED), view.inspect(CONTEXT, check).refusal());
            assertThrows(IllegalArgumentException.class, () -> registry.registerSimulation(
                new Adapter(new Manifest(V1, tool, 2, Set.of(check)))));
            registry.registerSimulation(new Adapter(module));
            assertTrue(view.inspect(CONTEXT, check).ready());
            assertTrue(registry.validate(example(), 0).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> new ActionRequest(V1, 1, example().intent(),
                3, example().window(), new Arguments.CurrentContext()));
            assertFalse(view.inspect(CONTEXT, describe(tool, "check")).ready());
        }
        try (var next = new MindSession(SCOPE, () -> 1, Set.of(), true)) {
            assertTrue(next.tools().find(check.key).isEmpty());
        }
    }

    @Test void collisionsAndPartialRegistrationAreRejectedAtomically() {
        assertThrows(IllegalArgumentException.class, () -> Tool.named("wty", "voice", "Fake"));
        assertThrows(IllegalArgumentException.class, () -> Tool.named("test", "illegal.name", "Bad"));
        assertThrows(IllegalArgumentException.class, () -> new Manifest(V1, tool, 3, Set.of(check, describe(tool, "check"))));
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(), true)) {
            var registry = mind.tools();
            registry.declare(module);
            var extra = describe(tool, "another");
            assertThrows(IllegalArgumentException.class, () -> registry.declare(new Manifest(V1, tool, 3, Set.of(extra, check))));
            assertTrue(registry.find(extra.key).isEmpty());
            var alias = Tool.named("test", "weather", "Alternate owner");
            assertThrows(IllegalArgumentException.class, () -> registry.declare(
                new Manifest(V1, alias, 3, Set.of(describe(alias, "another")))));
            registry.declare(new Manifest(V1, tool, 3, Set.of(extra)));
            registry.registerSimulation(new Adapter(module));
            assertEquals(Optional.of(Refusal.UNSUPPORTED), registry.inspect(CONTEXT, extra).refusal());
            assertEquals(16, registry.catalog().size());
        }
    }

    @Test void extensionCannotRelabelProtectedOperationsAsPublicQueries() {
        for (var effect : Set.of(Effect.PLAYED, Effect.COMPOSED, Effect.TURN_EMITTED, Effect.CHANGE_VERIFIED)) {
            assertThrows(IllegalArgumentException.class, () -> Capability.define(V1, tool, "unsafe",
                Check.class, Resource.READ_ONLY, effect, Set.of(Constraint.LOCAL_TRANSITION), Set.of(),
                Set.of(Mode.ORDINARY)));
        }
        assertThrows(IllegalArgumentException.class, () -> Capability.define(V1, tool, "unsafe",
            Arguments.Communicate.class, Resource.READ_ONLY, Effect.REVIEWED,
            Set.of(Constraint.LOCAL_TRANSITION), Set.of(), Set.of(Mode.ORDINARY)));
        assertThrows(IllegalArgumentException.class, () -> Capability.define(V1, tool, "unsafe",
            Check.class, Resource.READ_ONLY, Effect.OBSERVATION,
            Set.of(Constraint.VISIBLE), Set.of(Output.VISIBLE_FEATURE), Set.of(Mode.DEAD_SILENCE)));
    }

    @Test void largeModulesAreNotLimitedByDiagnosticSlots() {
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(), true)) {
            var moduleSet = new java.util.LinkedHashSet<Capability>();
            for (int i = 0; i < 128; i++) moduleSet.add(describe(tool, "c" + i));
            var large = new Manifest(V1, tool, 3, moduleSet);
            mind.tools().declare(large);
            mind.tools().registerSimulation(new Adapter(large));
            for (var c : moduleSet) assertTrue(mind.tools().inspect(CONTEXT, c).ready());
            assertEquals(128, mind.diagnostics().breakdown().size());
            assertFalse(mind.tools().inspect(CONTEXT, check).ready());
        }
    }

    @Test void catalogSaturationKeepsTheExistingModules() {
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(), true,
                wasthatyou.mind.knowledge.Knowledge.Limits.DEFAULT, 63)) {
            var registry = mind.tools();
            for (int i = 0; i < 49; i++) registry.declare(new Manifest(V1, tool, 3, Set.of(describe(tool, "c" + i))));
            var before = registry.catalog();
            assertEquals(63, before.size());
            assertThrows(IllegalArgumentException.class, () -> registry.declare(module));
            assertEquals(before, registry.catalog());
            assertEquals(Optional.of(Refusal.UNSUPPORTED), registry.inspect(CONTEXT, check).refusal());
        }
    }

    @Test void adapterFailureAndRecursiveCloseLeaveSessionUsable() {
        try (var mind = new MindSession(SCOPE, () -> 1, Set.of(), true)) {
            var registry = mind.tools();
            registry.declare(module);
            var adapter = new Adapter(module);
            registry.registerSimulation(adapter);
            adapter.onSnapshot = mind::close;
            assertEquals(Optional.of(Refusal.ADAPTER_FAILURE), registry.inspect(CONTEXT, check).refusal());
            adapter.onSnapshot = () -> registry.inspect(CONTEXT, check);
            assertEquals(Optional.of(Refusal.ADAPTER_FAILURE), registry.inspect(CONTEXT, check).refusal());
            adapter.onSnapshot = () -> {};
            adapter.failValidation = true;
            assertEquals(Optional.of(Refusal.ADAPTER_FAILURE), registry.validate(example(), 0));
            assertFalse(mind.diagnostics().toString().contains("private_sentinel"));
            adapter.failValidation = false;
            assertTrue(registry.validate(example(), 0).isEmpty());
        }
    }
}
