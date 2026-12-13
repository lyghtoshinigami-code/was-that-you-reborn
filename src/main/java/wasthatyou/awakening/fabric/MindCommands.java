package wasthatyou.awakening.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import wasthatyou.awakening.AdminView;
import wasthatyou.awakening.ObserverRuntime;

/** Use the same Brigadier tree in the server and in command tests. */
final class MindCommands {
    private MindCommands() {}

    static <S> void register(CommandDispatcher<S> dispatcher, Predicate<S> admin,
                             Function<S, ObserverRuntime> lookup, BiConsumer<S, String> reply) {
        var root = LiteralArgumentBuilder.<S>literal("wtymind").requires(admin);
        for (var action : AdminView.values()) {
            root.then(LiteralArgumentBuilder.<S>literal(action.literal).executes(context -> {
                S source = context.getSource();
                var runtime = lookup.apply(source);
                if (runtime == null || runtime.state() == ObserverRuntime.State.CLOSED) {
                    reply.accept(source, "THE MIND · sessão indisponível");
                    return 0;
                }
                for (var line : action.apply(runtime)) reply.accept(source, line);
                return action == AdminView.ON && !runtime.active()
                    && runtime.state() != ObserverRuntime.State.STARTING ? 0 : 1;
            }));
        }
        dispatcher.register(root);
    }
}
