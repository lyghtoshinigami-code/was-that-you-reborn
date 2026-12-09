package wasthatyou.voice;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Manual voice test harness. No autonomous speech, entity, planner or world mutations. */
public final class VoiceRuntime {
    private static boolean initialized;
    private VoiceRuntime() {}

    public static void initialize() {
        if (initialized) return;
        initialized=true;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            FirstWords.reset();
            FirstWords.setEnabled(true);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> FirstWords.reset());
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment) ->
            dispatcher.register(Commands.literal("wtyvoice")
                .then(Commands.literal("status").executes(ctx -> {
                    ctx.getSource().sendSuccess(()->Component.literal("[WTY] "+FirstWords.status()),false);
                    return 1;
                }))
                .then(Commands.literal("on").executes(ctx -> {
                    if (!VoiceConsent.privateOwner(ctx.getSource().getPlayerOrException())) return 0;
                    FirstWords.setEnabled(true); return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    if (!VoiceConsent.privateOwner(ctx.getSource().getPlayerOrException())) return 0;
                    FirstWords.setEnabled(false); return 1;
                }))
                .then(Commands.literal("synth").executes(ctx -> {
                    var player=ctx.getSource().getPlayerOrException();
                    if (!VoiceConsent.privateOwner(player) || !FirstWords.enabled()) return 0;
                    var origin=source(player);
                    if (origin==null) return 0;
                    FirstWords.request(player,origin,FirstWords.Intent.GREETING,true);
                    return 1;
                }))));
    }

    private static Vec3 source(ServerPlayer player) {
        var level=player.serverLevel();
        Vec3 direction=player.getLookAngle().multiply(1,0,1).normalize();
        if (direction.lengthSqr()<.01) direction=new Vec3(0,0,1);
        for (int distance:new int[]{6,4,3}) {
            Vec3 position=player.getEyePosition().subtract(direction.scale(distance));
            var block=BlockPos.containing(position);
            if (level.hasChunkAt(block) && level.getWorldBorder().isWithinBounds(block)
                    && level.getBlockState(block).getCollisionShape(level,block).isEmpty()) return position;
        }
        return null;
    }
}
