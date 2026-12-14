package wasthatyou.awakening.fabric;

import java.util.Set;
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
import wasthatyou.persistence.MindSavedData;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.perception.ObservationInbox;

/** Fabric owns the lifecycle. Only the accepted common-sound path may call acceptedSound. */
public final class MindInitializer implements ModInitializer {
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
            var root = server.getWorldPath(LevelResource.ROOT);
            Set<String> dimensions = server.levelKeys().stream().limit(ObservationInbox.MAX_ORIGINS + 1L)
                .map(key -> key.location().toString()).collect(Collectors.toUnmodifiableSet());
            if (server instanceof MindHost host) {
                boolean optIn = Boolean.getBoolean("wty.mind.shadow");
                startOpening(host, new ObserverRuntime(dimensions, MindSavedData.mount(server, root)), optIn);
            }
        } catch (RuntimeException failure) {
            stop(server);
        }
    }

    /** Explicit server operator opt-in. Read once per opening, so off and suspension always win. */
    static void startOpening(MindHost host, ObserverRuntime runtime, boolean optIn) {
        install(host, runtime);
        if (optIn) runtime.enable();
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
            // Only sky metadata, never a light source, block query, entity scan or player progression.
            var ambient = Ambience.UNKNOWN;
            if (runtime.buffered() < ObservationInbox.PER_TICK && level.dimensionType().hasSkyLight()
                    && !level.dimensionType().hasFixedTime()) {
                long time = Math.floorMod(level.getDayTime(), 24_000L);
                ambient = new Ambience(time < 12_000 ? Ambience.Cycle.DAY : Ambience.Cycle.NIGHT,
                    level.getSkyDarken() < 4 ? Ambience.Sky.BRIGHT : Ambience.Sky.DIM);
            }
            runtime.acceptedSound(level.dimension().location().toString(), position.x, position.y, position.z, start, ambient);
        } catch (RuntimeException failure) {
            runtime.adapterFailure();
        }
    }

    private static void tick(MinecraftServer server) {
        long start = System.nanoTime();
        var runtime = get(server);
        if (runtime != null) runtime.endTick(start);
    }
}
