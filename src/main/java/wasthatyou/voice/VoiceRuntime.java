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
                .then(Commands.literal("express").executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    if (!VoiceConsent.privateOwner(player) || !LanguageAcquisition.learningEnabled(player)
                            || !FirstWords.enabled()) {
                        player.sendSystemMessage(Component.literal("[WTY] Autorize o aprendizado no seu mundo privado."));
                        return 0;
                    }
                    var origin = source(player);
                    if (origin == null || FirstWords.busy()) {
                        player.sendSystemMessage(Component.literal("[WTY] Voz ocupada ou origem indisponível."));
                        return 0;
                    }
                    boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                            && player.getY() < player.serverLevel().getSeaLevel();
                    String vocabulary = LanguageAcquisition.vocabulary(player,true);
                    var server = player.getServer();
                    var id = player.getUUID();
                    var result = FirstWords.request(player,origin,FirstWords.Intent.GREETING,true,
                            previous -> ExpressionEngine.generate(underground,vocabulary,previous),
                            () -> FirstWords.enabled() && LanguageAcquisition.learningEnabled(player));
                    result.whenComplete((ok,error) -> server.execute(() -> {
                        var current = server.getPlayerList().getPlayer(id);
                        if (current == player)
                            current.sendSystemMessage(Component.literal("[WTY EXPRESSION] "
                                    + (Boolean.TRUE.equals(ok) ? "Fala gerada e reprodução iniciada."
                                    : "Não houve reprodução; consulte o log de expressão e CPU.")));
                    }));
                    return 1;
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
