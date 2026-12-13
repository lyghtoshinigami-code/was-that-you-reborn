package wasthatyou.awakening.fabric;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import wasthatyou.awakening.ObserverRuntime;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.perception.ObservationInbox;

/** Fabric owns the lifecycle. Only the accepted common-sound path may call acceptedSound. */
public final class MindInitializer implements ModInitializer {
    private final AtomicLong openings = new AtomicLong();

    @Override public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(MindInitializer::stop);
        ServerLifecycleEvents.SERVER_STOPPED.register(MindInitializer::stop);
        ServerTickEvents.END_SERVER_TICK.register(MindInitializer::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            MindCommands.register(dispatcher, source -> source.hasPermission(2), source -> get(source.getServer()),
                (source, line) -> source.sendSuccess(() -> Component.literal(line), false)));
    }

    private static ObserverRuntime get(MinecraftServer server) {
        return server instanceof MindHost host ? host.wtyMindObserver() : null;
    }

    private void start(MinecraftServer server) {
        try {
            // Lexical namespace only. No disk access, real-path resolution, world seed or player IDs.
            String root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
            var identity = new Context.Identity(UUID.nameUUIDFromBytes(root.getBytes(StandardCharsets.UTF_8)));
            var opening = new UUID(0, openings.incrementAndGet());
            Set<String> dimensions = server.levelKeys().stream().limit(ObservationInbox.MAX_ORIGINS + 1L)
                .map(key -> key.location().toString()).collect(Collectors.toUnmodifiableSet());
            install((MindHost) server, new ObserverRuntime(identity, opening, dimensions));
        } catch (RuntimeException failure) {
            stop(server);
        }
    }

    static void install(MindHost host, ObserverRuntime runtime) {
        var previous = host.wtyMindObserver();
        if (previous == runtime) return;
        host.wtyMindObserver(runtime);
        if (previous != null) previous.close();
    }

    private static void stop(MinecraftServer server) {
        if (server instanceof MindHost host) install(host, null);
    }

    public static void acceptedSound(ServerLevel level, Vec3 position) {
        long start = System.nanoTime();
        var server = level.getServer();
        if (!server.isSameThread()) return;
        var runtime = get(server);
        if (runtime == null || !runtime.active()) return;
        try {
            runtime.acceptedSound(level.dimension().location().toString(), position.x, position.y, position.z, start);
        } catch (RuntimeException failure) {
            runtime.adapterFailure();
        }
    }

    private static void tick(MinecraftServer server) {
        long start = System.nanoTime();
        var runtime = get(server);
        if (runtime != null && runtime.active()) runtime.endTick(start);
    }
}
