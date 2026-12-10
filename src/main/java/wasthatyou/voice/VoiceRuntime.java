package wasthatyou.voice;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Voice diagnostics and opt-in fictional ambient expression. No body or world mutations. */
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
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { FirstWords.reset(); AmbientExpression.reset(); });
        ServerTickEvents.END_SERVER_TICK.register(AmbientExpression::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment) -> dispatcher.register(
            Commands.literal("wtydictionary")
                .then(Commands.literal("status").executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("[WTY DICTIONARY] lemas=" + NativeDictionary.lemmas() + " | formas=" + NativeDictionary.size()), false);
                    return 1;
                }))
                .then(Commands.literal("lookup").then(Commands.argument("expression",StringArgumentType.greedyString()).executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    if (!VoiceConsent.privateOwner(player)) return 0;
                    var entry = NativeDictionary.lookup(StringArgumentType.getString(ctx,"expression"));
                    player.sendSystemMessage(Component.literal(entry == null ? "[WTY DICTIONARY] Não encontrado." : "[WTY DICTIONARY] " + entry.lemma() + " | " + entry.part() + " | " + entry.meaning()));
                    return entry == null ? 0 : 1;
                })))));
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
                .then(Commands.literal("ambient")
                    .then(Commands.literal("text").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),1)))
                    .then(Commands.literal("original").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),2)))
                    .then(Commands.literal("off").executes(ctx -> AmbientExpression.configure(ctx.getSource().getPlayerOrException(),0)))
                    .then(Commands.literal("status").executes(ctx -> AmbientExpression.status(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("express")
                    .executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.UNDERSTAND))
                    .then(Commands.literal("preview").executes(ctx -> preview(ctx.getSource().getPlayerOrException(), NativeGrammar.Intent.UNDERSTAND))
                        .then(Commands.literal("explore").executes(ctx -> preview(ctx.getSource().getPlayerOrException(), NativeGrammar.Intent.EXPLORE)))
                        .then(Commands.literal("reflect").executes(ctx -> preview(ctx.getSource().getPlayerOrException(), NativeGrammar.Intent.REFLECT))))
                    .then(Commands.literal("native").executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.UNDERSTAND)))
                    .then(Commands.literal("explore").executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.EXPLORE)))
                    .then(Commands.literal("reflect").executes(ctx -> fragmentExpression(ctx.getSource().getPlayerOrException(),NativeGrammar.Intent.REFLECT)))
                    .then(Commands.literal("synthetic").executes(ctx -> express(ctx.getSource().getPlayerOrException(),false,NativeGrammar.Intent.UNDERSTAND)))
                    .then(Commands.literal("qwen").executes(ctx -> express(ctx.getSource().getPlayerOrException(),true,NativeGrammar.Intent.UNDERSTAND))))
                .then(Commands.literal("synth").executes(ctx -> {
                    var player=ctx.getSource().getPlayerOrException();
                    if (!VoiceConsent.privateOwner(player) || !FirstWords.enabled()) return 0;
                    var origin=source(player);
                    if (origin==null) return 0;
                    FirstWords.request(player,origin,FirstWords.Intent.GREETING,true);
                    return 1;
                }))));
    }

    private static int fragmentExpression(ServerPlayer player, NativeGrammar.Intent intent) {
        if (!VoiceConsent.privateOwner(player)) return 0;
        boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                && player.getY() < player.serverLevel().getSeaLevel();
        return VoiceEcho.nativeExpression(player,source(player),intent,underground);
    }

    private static int preview(ServerPlayer player, NativeGrammar.Intent intent) {
        if (!VoiceConsent.privateOwner(player)) return 0;
        boolean underground = !player.serverLevel().canSeeSky(player.blockPosition())
                && player.getY() < player.serverLevel().getSeaLevel();
        var familiar = LanguageAcquisition.learningEnabled(player)
                ? LanguageMemory.get(player).lexicon.familiarWords() : java.util.Set.<String>of();
        String line = NativeGrammar.compose(intent,underground,"",familiar,java.util.concurrent.ThreadLocalRandom.current());
        player.sendSystemMessage(Component.literal("[WTY PREVIEW | " + intent + "] " + line));
        return line.isBlank() ? 0 : 1;
    }

    private static int express(ServerPlayer player, boolean qwen, NativeGrammar.Intent intent) {
                    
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
                    String vocabulary = qwen ? LanguageAcquisition.vocabulary(player,true) : "";
                    var familiar = LanguageMemory.get(player).lexicon.familiarWords();
                    var server = player.getServer();
                    var id = player.getUUID();
                    var result = FirstWords.request(player,origin,FirstWords.Intent.GREETING,true,
                            previous -> qwen ? ExpressionEngine.generate(underground,vocabulary,previous)
                                    : NativeGrammar.generate(intent,underground,previous,familiar),
                            () -> FirstWords.enabled() && LanguageAcquisition.learningEnabled(player));
                    result.whenComplete((ok,error) -> server.execute(() -> {
                        var current = server.getPlayerList().getPlayer(id);
                        if (current == player)
                            current.sendSystemMessage(Component.literal("[WTY EXPRESSION] "
                                    + (Boolean.TRUE.equals(ok) ? "Solicitação concluída; consulte PLAYBACK_STARTED ou CHOSEN_SILENCE."
                                    : "Não houve reprodução; consulte o log de expressão e CPU.")));
                    }));
                    return 1;

    }

    static Vec3 source(ServerPlayer player) {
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
