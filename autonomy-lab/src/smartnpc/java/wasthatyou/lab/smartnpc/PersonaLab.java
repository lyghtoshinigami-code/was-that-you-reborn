package wasthatyou.lab.smartnpc;

import com.pla.smart_npc.entity.PlayerNpcEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PersonaLab implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("WTY-PERSONA");
    public static String role(PlayerNpcEntity npc) {
        if (npc.getUsername() == null) return "";
        String name = npc.getUsername().getSkinName();
        if ("WTYOther".equalsIgnoreCase(name)) return "other";
        if ("WTYMimic".equalsIgnoreCase(name)) return "mimic";
        return "";
    }
    public static boolean sees(PlayerNpcEntity npc, ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && npc.isAlive()
            && npc.level() == player.level() && npc.distanceToSqr(player) <= 576
            && npc.hasLineOfSight(player);
    }
    public static void witnessed(ServerPlayer player, BlockPos pos, PersonaMemory.Activity activity) {
        if (player.isCreative() || player.isSpectator() || !(player.level() instanceof ServerLevel level)) return;
        for (PlayerNpcEntity npc : level.getEntitiesOfClass(PlayerNpcEntity.class,
                player.getBoundingBox().inflate(24), n -> !role(n).isEmpty())) {
            if (!sees(npc, player) || npc.distanceToSqr(Vec3.atCenterOf(pos)) > 576) continue;
            // Require an unobstructed ray to the action location as well as to the actor.
            // Ignore the target block itself, which may be newly placed.
            var hit = level.clip(new net.minecraft.world.level.ClipContext(
                npc.getEyePosition(), Vec3.atCenterOf(pos),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, npc));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && !hit.getBlockPos().equals(pos)) continue;
            PersonaMemory m = ((MemoryAccess) npc).wty$memory();
            var before = m.preference();
            m.observe(activity);
            if (before != m.preference())
                LOG.info("{} learned preference {} from witnessed {}", role(npc), m.preference(), activity);
        }
    }
    @Override public void onInitialize() {
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if (entity instanceof PlayerNpcEntity npc && npc.level() instanceof ServerLevel level)
                SmartOtherDirector.died(npc,level.getServer());
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer serverPlayer)) return;
            if (state.getBlock() instanceof CropBlock)
                witnessed(serverPlayer, pos, PersonaMemory.Activity.FARMING);
            else if (state.is(BlockTags.MINEABLE_WITH_PICKAXE))
                witnessed(serverPlayer, pos, PersonaMemory.Activity.MINING);
            else if (state.is(BlockTags.LOGS))
                witnessed(serverPlayer, pos, PersonaMemory.Activity.EXPLORING);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("wtylab").requires(s -> s.hasPermission(2))
                .then(Commands.literal("spawn")
                    .then(Commands.literal("other").executes(c -> spawn(c.getSource(), "WTYOther", "other")))
                    .then(Commands.literal("mimic").executes(c -> spawn(c.getSource(), "WTYMimic", "mimic"))))
                .then(Commands.literal("status").executes(c -> {
                    int n = 0;
                    for (ServerLevel level : c.getSource().getServer().getAllLevels()) {
                        for (Entity e : level.getAllEntities()) {
                            if (!(e instanceof PlayerNpcEntity npc) || role(npc).isEmpty() || !npc.isAlive()) continue;
                            var m = ((MemoryAccess) npc).wty$memory();
                            String info = role(npc) + " | job=" + npc.getSelectedDailyJobDisplayText()
                                + " | task=" + npc.getCurrentAiState() + " " + npc.getCurrentAiDetail()
                                + ("other".equals(role(npc)) ? " | settlement=" + (((ResidenceAccess)npc).wty$maySettle() ? "unlocked" : "waiting for player home") : "")
                                + " | invisible=" + npc.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY)
                                + " | hp=" + npc.getHealth() + " | sightings=" + m.sightings()
                                + " | observed=" + m.observations() + " | preference=" + m.preference()
                                + " | scores=" + java.util.Arrays.toString(m.snapshot());
                            c.getSource().sendSuccess(() -> Component.literal(info), false);
                            n++;
                        }
                    }
                    if (n == 0) c.getSource().sendSuccess(() -> Component.literal("No loaded WTY NPCs."), false);
                    return n;
                }))));
        LOG.info("WTY persona lab initialized; movement and work remain Smart NPC owned");
    }
    private static int spawn(net.minecraft.commands.CommandSourceStack source, String name, String role)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if ("other".equals(role) && Boolean.getBoolean("wty.otherSurvivalPlaytest")
                && SmartOtherDirector.hasRecordedOther(source.getServer())) {
            source.sendFailure(Component.literal("The persistent Other already exists (possibly unloaded)."));
            return 0;
        }
        for (ServerLevel level : source.getServer().getAllLevels())
            for (Entity e : level.getAllEntities())
                if (e instanceof PlayerNpcEntity npc && npc.isAlive() && role.equals(role(npc))) {
                    source.sendFailure(Component.literal("A loaded " + role + " already exists."));
                    return 0;
                }
        return source.getServer().getCommands().getDispatcher().execute("smart_npc spawn_player " + name, source);
    }
}
