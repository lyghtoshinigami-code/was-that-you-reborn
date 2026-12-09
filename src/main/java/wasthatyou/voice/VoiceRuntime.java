package wasthatyou.voice;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Minimal voice-only gameplay. No physical entity, model planner or world mutations. */
public final class VoiceRuntime {
    private static boolean initialized;
    private static long nextOpportunity;
    private VoiceRuntime() {}

    public static void initialize() {
        if (initialized) return;
        initialized=true;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            FirstWords.reset();
            FirstWords.setEnabled(true);
            nextOpportunity=server.overworld().getGameTime()+600;
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> FirstWords.reset());
        ServerTickEvents.END_SERVER_TICK.register(VoiceRuntime::tick);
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

    private static void tick(MinecraftServer server) {
        long now=server.overworld().getGameTime();
        if (now<nextOpportunity || !FirstWords.enabled() || !WTYVoicePlugin.isAvailable()) return;
        nextOpportunity=now+400;
        if (server.getPlayerList().getPlayerCount()!=1) return;
        var player=server.getPlayerList().getPlayers().getFirst();
        if (!VoiceConsent.privateOwner(player) || !player.isAlive() || player.isSpectator()
                || player.isSleeping() || !VoiceConsent.echoAllowed(player)
                || VoicePlayback.isPlaying(player.getUUID()) || FirstWords.busy()) return;
        var origin=source(player);
        if (origin==null) return;
        // Self-echo remains subject to the original private-world, connection,
        // repertoire and consent gates. No arbitrary text or other player's voice.
        if (VoiceEcho.tryNatural(player,origin)) {
            nextOpportunity=now+1200+player.getRandom().nextInt(1201);
            return;
        }
        if (!FirstWords.ready(now) || player.getRandom().nextInt(5)!=0) return;
        var level=player.serverLevel();
        String[] lines={"Que estranho.","Pera aí.","Não entendi.","Aqui.","Ah, tá."};
        String phrase=lines[player.getRandom().nextInt(lines.length)];
        FirstWords.express(player,origin,previous -> phrase.equalsIgnoreCase(previous)
                ? new FreeExpression.Line(FreeExpression.Intent.SILENCE,FreeExpression.Tone.QUIET,"",FreeExpression.Topic.NONE)
                : new FreeExpression.Line(FreeExpression.Intent.CONTACT,FreeExpression.Tone.QUIET,phrase,FreeExpression.Topic.CONTACT),
                () -> FirstWords.enabled() && VoiceConsent.echoAllowed(player) && player.isAlive()
                        && !player.isSpectator() && !player.isSleeping() && player.serverLevel()==level);
        nextOpportunity=now+1200+player.getRandom().nextInt(1201);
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
