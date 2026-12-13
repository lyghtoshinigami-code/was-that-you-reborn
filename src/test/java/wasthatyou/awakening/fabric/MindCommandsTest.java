package wasthatyou.awakening.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import wasthatyou.awakening.ObserverRuntime;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.tools.Capability;
import static org.junit.jupiter.api.Assertions.*;

class MindCommandsTest {
    private static final class Host implements MindHost {
        ObserverRuntime runtime;
        @Override public ObserverRuntime wtyMindObserver() { return runtime; }
        @Override public void wtyMindObserver(ObserverRuntime value) { runtime = value; }
    }

    private record Source(int permission, List<String> replies) {}
    private final Host host = new Host();
    private final Source admin = new Source(2, new ArrayList<>());
    private final CommandDispatcher<Source> dispatcher = new CommandDispatcher<>();

    MindCommandsTest() {
        MindCommands.register(dispatcher, source -> source.permission() >= 2, source -> host.wtyMindObserver(),
            (source, line) -> source.replies().add(line));
    }

    private static ObserverRuntime opening(long id) {
        return new ObserverRuntime(new Context.Identity(new UUID(7, id)), new UUID(8, id), Set.of("test:sentinel"));
    }

    private String execute(String subcommand) throws CommandSyntaxException {
        admin.replies().clear();
        assertEquals(1, dispatcher.execute("wtymind " + subcommand, admin));
        return String.join("\n", admin.replies());
    }

    @Test void replacementAndBothShutdownNotificationsReleaseExactlyThePreviousOpening() {
        var a = opening(1);
        var b = opening(2);
        MindInitializer.install(host, a);
        a.enable();
        MindInitializer.install(host, a);
        assertTrue(a.active());
        MindInitializer.install(host, b);
        assertEquals(ObserverRuntime.State.CLOSED, a.state());
        assertSame(b, host.runtime);
        assertEquals(ObserverRuntime.State.OFF, b.state());
        MindInitializer.install(host, null);
        MindInitializer.install(host, null);
        assertNull(host.runtime);
        assertEquals(ObserverRuntime.State.CLOSED, b.state());
    }

    @Test void allEightLiteralsRequireAdministratorAndTakeNoUserArguments() {
        var guest = new Source(1, new ArrayList<>());
        MindInitializer.install(host, opening(1));
        var root = dispatcher.getRoot().getChild("wtymind");
        var names = root.getChildren().stream().map(node -> node.getName()).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("on", "off", "status", "tools", "knowledge", "reasoning", "history", "performance",
            "memory", "persistence", "evolution"), names);
        for (var node : root.getChildren()) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("wtymind " + node.getName(), guest));
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("wtymind " + node.getName() + " player", admin));
        }
        assertTrue(guest.replies().isEmpty());
        assertTrue(admin.replies().isEmpty());
        assertEquals(ObserverRuntime.State.OFF, host.runtime.state());
    }

    @Test void commandsRenderActualValuesAndAReadDoesNotAdvanceTheClock() throws CommandSyntaxException {
        MindInitializer.install(host, opening(1));
        assertTrue(execute("status").contains("OFF"));
        assertTrue(execute("on").contains("ACTIVE"));
        host.runtime.acceptedSound("test:sentinel", 234567, 15, 42, System.nanoTime());
        host.runtime.endTick(System.nanoTime());
        var before = host.runtime.summary();
        assertTrue(execute("knowledge").contains("fatos adquiridos 1"));
        String tools = execute("tools");
        for (var capability : Capability.values()) assertTrue(tools.contains(capability.key.toString()));
        assertTrue(tools.contains("Somente simulação"));
        assertTrue(tools.contains("Planejadas e indisponíveis (13)"));
        assertTrue(execute("reasoning").contains("UNAVAILABLE / NOT_INTEGRATED"));
        assertTrue(execute("history").contains("Tick 1"));
        String performance = execute("performance");
        for (String metric : List.of("1/1200", "Núcleo", "Adaptador", "p50", "p95", "p99", "pico", "saturação"))
            assertTrue(performance.contains(metric));
        assertEquals(before, host.runtime.summary());
        assertTrue(execute("off").contains("OFF"));
        assertTrue(execute("history").contains("Sem amostras"));
    }

    @Test void newDiagnosticsDescribeTheActualStorageAndKeepCountsSeparate() throws CommandSyntaxException {
        MindInitializer.install(host, opening(1));
        assertTrue(execute("persistence").contains("Apenas RAM"));
        execute("on");
        host.runtime.acceptedSound("test:sentinel", 0, 0, 0, System.nanoTime());
        host.runtime.endTick(System.nanoTime());
        assertTrue(execute("memory").contains("nesta geração 1"));
        assertTrue(execute("evolution").contains("promoções nesta abertura 0"));
        assertTrue(execute("performance").contains("Pico do núcleo · tick 1"));
        execute("off");
        assertTrue(execute("memory").contains("nesta geração 0"));
    }

    @Test void noHostAndClosedHostFailWithoutImplicitCreation() throws CommandSyntaxException {
        assertEquals(0, dispatcher.execute("wtymind on", admin));
        assertNull(host.runtime);
        var closed = opening(3);
        closed.close();
        MindInitializer.install(host, closed);
        assertEquals(0, dispatcher.execute("wtymind on", admin));
        assertEquals(ObserverRuntime.State.CLOSED, closed.state());
        assertTrue(admin.replies().stream().allMatch(s -> s.contains("indisponível")));
    }
}
