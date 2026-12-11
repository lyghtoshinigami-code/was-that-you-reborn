package wasthatyou.darkness;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/** Server-authoritative exposure. No dependency on the speech runtime. */
public final class DarknessRuntime {
    private record State(int ticks, boolean active) {}
    private static final Map<ServerPlayer, State> states = new IdentityHashMap<>();
    private static int tick;
    private DarknessRuntime() {}

    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(DarknessPayload.TYPE, DarknessPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LightRepelledPayload.TYPE, LightRepelledPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(DarknessRuntime::update);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { states.clear(); tick = 0; });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("wtydark")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    State state = states.getOrDefault(p, new State(0, false));
                    ctx.getSource().sendSuccess(() -> Component.literal("[WTY DARKNESS] active=" +
                        state.active + " exposure=" + state.ticks + "/" + DarknessRules.FATAL_TICKS +
                        " stage=" + DarknessRules.stage(state.ticks)), false);
                    return 1;
                }))));
    }

    private static void update(MinecraftServer server) {
        tick++;
        var players = server.getPlayerList().getPlayers();
        states.keySet().retainAll(players);
        for (ServerPlayer p : players) {
            var level = p.serverLevel();
            boolean active = level.dimension().equals(Level.OVERWORLD);
            BlockPos feet = p.blockPosition();
            BlockPos eyes = BlockPos.containing(p.getEyePosition());
            boolean eligible = active && p.isAlive() && !p.isCreative() &&
                    !p.isSpectator() && !p.isSleeping() &&
                    level.hasChunkAt(feet) && level.hasChunkAt(eyes);
            boolean dark = false;
            int block = 0;
            if (eligible) {
                block = Math.max(level.getBrightness(LightLayer.BLOCK, feet),
                        level.getBrightness(LightLayer.BLOCK, eyes));
                int sky = Math.max(level.getBrightness(LightLayer.SKY, feet),
                        level.getBrightness(LightLayer.SKY, eyes));
                dark = DarknessRules.isDark(block, sky, level.getDayTime());
            }
            State old = states.getOrDefault(p, new State(0, false));
            int next = DarknessRules.nextExposure(old.ticks, eligible, dark);
            State state = new State(next, active);
            states.put(p, state);
            if (ServerPlayNetworking.canSend(p, DarknessPayload.TYPE) &&
                    (tick % 10 == 0 || (old.ticks == 0 && next > 0) || next == TerrorCues.HUSH_TICK || next == DarknessRules.FATAL_TICKS || old.active != active || DarknessRules.stage(old.ticks) !=
                            DarknessRules.stage(next) || (old.ticks > 0 && next == 0))) {
                ServerPlayNetworking.send(p, new DarknessPayload(active, next));
            }
            if (next==30) wasthatyou.fragilelight.RebornAdvancements.award(p,"something_is_wrong");
            if (next==0 && DarknessRules.lightRepelled(old.ticks, eligible, block))
                wasthatyou.fragilelight.RebornAdvancements.award(p,"not_yet");
            if (next == 0 && DarknessRules.lightRepelled(old.ticks, eligible, block)
                    && ServerPlayNetworking.canSend(p, LightRepelledPayload.TYPE)) {
                // The ordinary reset packet is sent first; the reaction is one-shot.
                ServerPlayNetworking.send(p, new LightRepelledPayload(old.ticks));
            }
            if (next == DarknessRules.FATAL_TICKS) {
                states.put(p, new State(0, active));
                p.sendSystemMessage(Component.translatable("message.was-that-you.dark_terror"));
                p.kill();
                if (!p.isAlive()) wasthatyou.fragilelight.RebornAdvancements.award(p,"too_late");
            }
        }
    }
}
