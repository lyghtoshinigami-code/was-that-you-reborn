package wasthatyou.lab.smartnpc;

import com.pla.smart_npc.entity.PlayerNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;

/** REBORN playtest: one persistent native NPC, no competing work controller. */
public final class SmartOtherDirector {
    private SmartOtherDirector() {}
    private static final class Ledger extends SavedData {
        private UUID npc;
        static Ledger load(CompoundTag tag, HolderLookup.Provider registries) {
            Ledger ledger = new Ledger();
            if (tag.hasUUID("Other")) ledger.npc = tag.getUUID("Other");
            return ledger;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            if (npc != null) tag.putUUID("Other", npc);
            return tag;
        }
        void remember(UUID id) { npc = id; setDirty(); }
    }
    private static Ledger ledger(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(Ledger::new, Ledger::load, null), "wty_smart_other");
    }
    public static boolean hasRecordedOther(MinecraftServer server) { return ledger(server).npc != null; }
    public static void died(PlayerNpcEntity npc, MinecraftServer server) {
        if (!"other".equals(PersonaLab.role(npc))) return;
        Ledger saved = ledger(server);
        if (npc.getUUID().equals(saved.npc)) saved.remember(null);
    }
    private static PlayerNpcEntity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (id != null) {
                if (level.getEntity(id) instanceof PlayerNpcEntity npc && npc.isAlive()
                        && "other".equals(PersonaLab.role(npc))) return npc;
            } else {
                for (var entity : level.getAllEntities())
                    if (entity instanceof PlayerNpcEntity npc && npc.isAlive()
                            && "other".equals(PersonaLab.role(npc))) return npc;
            }
        }
        return null;
    }
    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.isSleeping();
    }
    private static boolean outsideView(ServerLevel level, Vec3 pos) {
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || p.distanceToSqr(pos) > 96 * 96) continue;
            Vec3 eye = p.getEyePosition();
            for (double y : new double[]{0.1, 0.9, 1.7}) {
                Vec3 sample = pos.add(0,y,0), delta = sample.subtract(eye);
                if (delta.lengthSqr() < 16) return false;
                if (delta.normalize().dot(p.getLookAngle()) >= 0.05
                        && level.clip(new ClipContext(eye,sample,ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE,p)).getType() == HitResult.Type.MISS) return false;
            }
        }
        return true;
    }
    private static Vec3 spot(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double angle = level.random.nextDouble()*Math.PI*2;
        for (int i=0;i<24;i++) {
            double a=angle+i*2.399963;
            int radius=24+level.random.nextInt(13);
            BlockPos center=BlockPos.containing(player.position().add(Math.cos(a)*radius,0,Math.sin(a)*radius));
            for (int dy : new int[]{0,1,-1,2,-2,3,-3,4,-4,6,-6}) {
                BlockPos p=center.above(dy);
                if (!level.hasChunkAt(p)||!level.hasChunkAt(p.below())||!level.hasChunkAt(p.above())
                        ||!level.getWorldBorder().isWithinBounds(p)
                        ||!level.getBlockState(p.below()).isSolidRender(level,p.below())
                        ||level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) continue;
                Vec3 pos=Vec3.atBottomCenterOf(p);
                AABB box=new AABB(pos.x-.35,pos.y,pos.z-.35,pos.x+.35,pos.y+1.9,pos.z+.35);
                if (level.noCollision(box)&&!level.containsAnyLiquid(box)&&outsideView(level,pos)) return pos;
            }
        }
        return null;
    }
    public static void tick(MinecraftServer server) {
        ServerLevel level=server.overworld();
        if (level.getGameTime()%100!=0) return;
        Ledger saved=ledger(server);
        PlayerNpcEntity npc=find(server,saved.npc);
        if (npc==null && saved.npc!=null) return; // Never duplicate an unloaded saved body.
        if (npc!=null && saved.npc==null) saved.remember(npc.getUUID());
        if (npc==null) {
            if (level.getDayTime()<24000 || Math.floorMod(level.getDayTime(),24000L)>=13000) return;
            ServerPlayer player=level.players().stream().filter(SmartOtherDirector::eligible).findFirst().orElse(null);
            if (player==null) return;
            Vec3 point=spot(player);
            if (point==null) return;
            try {
                server.getCommands().getDispatcher().execute("smart_npc spawn_player WTYOther",
                    player.createCommandSourceStack().withPermission(4).withPosition(point).withSuppressedOutput());
                PlayerNpcEntity created=find(server,null);
                if (created!=null) {
                    saved.remember(created.getUUID());
                    PersonaLab.LOG.info("REBORN Other appeared near player, persistent id={}", created.getUUID());
                }
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                PersonaLab.LOG.warn("REBORN Other could not spawn: {}",ex.getMessage());
            }
            return;
        }
        if (!(npc.level() instanceof ServerLevel current)) return;
        ServerPlayer player=null;
        double distance=Double.MAX_VALUE;
        for (ServerPlayer p:current.players()) {
            if (!eligible(p)) continue;
            double d=npc.distanceToSqr(p);
            if (d<distance) {distance=d;player=p;}
        }
        if (player==null||distance<=48*48||npc.isSleeping()||npc.isHealing()||npc.isPassenger()
                ||npc.isVehicle()||npc.getTarget()!=null||npc.isInWater()||npc.isInLava()||npc.isOnFire()) return;
        // Only reposition when native work is idle and neither endpoint is visible.
        String task=npc.getCurrentAiState();
        if (!PlayerNpcEntity.AI_IDLE.equals(task)&&!"ai.player_npc.looking_for_work".equals(task)) return;
        if (!outsideView(current,npc.position())) return;
        Vec3 dest=spot(player);
        if (dest==null||!outsideView(current,npc.position())) return;
        npc.getNavigation().stop();
        npc.teleportTo(dest.x,dest.y,dest.z);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.fallDistance=0;
        PersonaLab.LOG.info("REBORN Other relocated off-screen");
    }
}
