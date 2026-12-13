package wasthatyou.mind;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;
import wasthatyou.mind.diagnostics.Diagnostics.*;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.tools.Capability;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.mind.Fixtures.*;

class ArchitectureTest {
    private static final String ROOT = "wasthatyou.mind.";
    private static final Map<String, Set<String>> IMPORTS = Map.of(
        "domain", Set.of(),
        "diagnostics", Set.of("domain"),
        "perception", Set.of("domain", "diagnostics"),
        "tools", Set.of("domain", "perception"),
        "evolution", Set.of("domain", "perception", "tools", "reasoning"),
        "reasoning", Set.of("domain", "perception", "tools", "knowledge"),
        "ports", Set.of("domain", "perception"),
        "knowledge", Set.of("domain", "diagnostics", "perception"),
        "foundation", Set.of("domain", "diagnostics", "perception", "tools", "knowledge", "reasoning"));

    @Test void compiledDependenciesAreAcyclicAndNative() throws Exception {
        var root = MindSession.class.getProtectionDomain().getCodeSource().getLocation();
        var classes = Path.of(root.toURI()).resolve("wasthatyou/mind");
        var report = new StringWriter();
        var writer = new PrintWriter(report);
        var jdeps = ToolProvider.findFirst("jdeps").orElseThrow();
        int status = jdeps.run(writer, writer, "-q", "-verbose:class", "-filter:none", classes.toString());
        assertEquals(0, status, report::toString);

        var edges = new HashMap<String, Set<String>>();
        var packages = new HashSet<String>();
        for (var line : report.toString().lines().toList()) {
            var parts = line.strip().split("\\s+");
            if (!parts[0].startsWith(ROOT)) continue;
            var from = topLevel(parts[0]);
            var owner = layer(from);
            packages.add(owner);
            var destination = parts[2];
            if (destination.startsWith("java.")) {
                assertEquals("java.base", parts[3], line);
                assertTrue(destination.startsWith("java.lang.") || destination.startsWith("java.util."), line);
                assertFalse(Set.of("java.lang.ProcessBuilder", "java.lang.Runtime", "java.util.ServiceLoader",
                    "java.lang.System").contains(destination), line);
                if (destination.equals("java.lang.Thread")) assertEquals(MindSession.class.getName(), from);
                continue;
            }
            assertTrue(destination.startsWith(ROOT), line);
            var to = topLevel(destination);
            assertTrue(owner.equals(layer(to)) || IMPORTS.get(owner).contains(layer(to)), line);
            if (!from.equals(to)) edges.computeIfAbsent(from, ignored -> new HashSet<>()).add(to);
        }
        assertEquals(IMPORTS.keySet(), packages, "jdeps must cover the entire foundation");
        assertTrue(edges.containsKey(MindSession.class.getName()));
        var visited = new HashSet<String>();
        for (String node : edges.keySet()) visit(node, edges, new HashSet<>(), visited);
    }

    private static String topLevel(String name) {
        int split = name.indexOf('$');
        return split < 0 ? name : name.substring(0, split);
    }

    private static String layer(String name) {
        return name.substring(ROOT.length(), name.indexOf('.', ROOT.length()));
    }

    private static void visit(String node, Map<String, Set<String>> edges, Set<String> active, Set<String> visited) {
        if (visited.contains(node)) return;
        assertTrue(active.add(node), () -> "Cycle through " + node + " in " + active);
        for (String next : edges.getOrDefault(node, Set.of())) visit(next, edges, active, visited);
        active.remove(node);
        visited.add(node);
    }

    @Test void diagnosticsHaveClosedFieldsAndBoundedRepresentation() {
        for (var type : Set.of(Event.class, Version.class, Metric.class)) {
            for (var component : type.getRecordComponents()) {
                assertTrue(Set.of(long.class, int.class, Mode.class, Version.class, Metric.class, Stage.class,
                    Code.class).contains(component.getType()), component::toString);
            }
        }
        for (var mode : Mode.values()) for (var stage : Stage.values()) for (var code : Code.values()) {
            var event = new Event(new Version(1, Integer.MAX_VALUE), Long.MAX_VALUE, mode,
                new Metric(stage, 63, code), Long.MAX_VALUE, Integer.MAX_VALUE);
            assertTrue(event.toString().getBytes(StandardCharsets.UTF_8).length <= 512);
        }
        var context = new Context(SCOPE, "test:private_sentinel", 3, Mode.ORDINARY);
        var origin = new Origin(context, Source.PURSUER_SOUND);
        try (var mind = new MindSession(SCOPE, () -> 1201, Set.of(origin), true)) {
            new Sensor(mind, origin).emit(31, 1200, 1600);
            var evidence = mind.drain().getFirst();
            mind.tools().inspect(context, Capability.INVESTIGATE_SAMPLE);
            var trace = mind.diagnostics();
            assertEquals(1L, trace.breakdown().get(new Metric(Stage.DISCOVERY,
                Capability.INVESTIGATE_SAMPLE.ordinal(), Code.UNAVAILABLE)));
            for (var secret : Set.of(context.dimension(), SCOPE.token().toString(),
                    SCOPE.identity().save().toString(), evidence.report().cell().toString())) {
                assertFalse(trace.toString().contains(secret));
            }
        }
    }
}
