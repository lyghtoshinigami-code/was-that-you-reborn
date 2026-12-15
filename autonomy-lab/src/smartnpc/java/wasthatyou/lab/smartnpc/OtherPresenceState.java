package wasthatyou.lab.smartnpc;

import com.pla.smart_npc.entity.PlayerNpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;

/** Last confirmed encounter, no global player-position tracking or teleportation. */
public final class OtherPresenceState {
    private UUID seenId;
    private Vec3 seenPos;
    private long seenAt = -10000;
    private long nextCloak;
    private String previousState = "";
    public Vec3 anchor(ServerLevel level) {
        return seenPos != null && level.getGameTime() - seenAt >= 0 && level.getGameTime() - seenAt <= 1200 ? seenPos : null;
    }
    public ServerPlayer visiblePlayer(PlayerNpcEntity npc, ServerLevel level) {
        ServerPlayer best = null;
        double distance = 48 * 48;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            double d = npc.distanceToSqr(p);
            if (d < distance && npc.hasLineOfSight(p)) { distance = d; best = p; }
        }
        return best;
    }
    public void tick(PlayerNpcEntity npc, ServerLevel level) {
        if (npc.tickCount % 20 != 0) return;
        ServerPlayer p = visiblePlayer(npc, level);
        if (p != null) { seenId = p.getUUID(); seenPos = p.position(); seenAt = level.getGameTime(); }
        String state = npc.getCurrentAiState();
        boolean fleeing = "ai.player_npc.cautious_avoiding".equals(state) || "ai.player_npc.scared_hiding".equals(state);
        if (fleeing && !state.equals(previousState) && p != null && npc.distanceToSqr(p) < 400) cloak(npc, level, "escape");
        previousState = state;
    }
    public void cloak(PlayerNpcEntity npc, ServerLevel level, String reason) {
        long now = level.getGameTime();
        if (now < nextCloak || npc.hasEffect(MobEffects.INVISIBILITY)) return;
        // Finite vanilla effect; automatically expires even if task is interrupted.
        npc.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, false, false, false));
        nextCloak = now + 800 + npc.getRandom().nextInt(401);
        PersonaLab.LOG.info("Other cloak: {}", reason);
    }
    public void save(CompoundTag tag) {
        tag.putLong("WTYNextCloak", nextCloak);
        // Encounter coordinates deliberately not restored across world/dimension loads.
    }
    public void load(CompoundTag tag) {
        nextCloak = Math.max(0, tag.getLong("WTYNextCloak"));
        seenId = null; seenPos = null; seenAt = -10000; previousState = "";
    }
}
