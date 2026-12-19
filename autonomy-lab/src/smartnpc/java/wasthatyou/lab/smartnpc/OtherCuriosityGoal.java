package wasthatyou.lab.smartnpc;

import com.pla.smart_npc.entity.PlayerNpcEntity;
import com.pla.smart_npc.util.PlayerNpcAiWorkBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;

/** One bounded curiosity episode in the same selector as native work and safety goals. */
public final class OtherCuriosityGoal extends Goal {
    private final PlayerNpcEntity npc;
    private final OtherPresenceState state;
    private int nextAttempt = 200;
    private int until;
    private Vec3 focus;
    private Path path;
    public OtherCuriosityGoal(PlayerNpcEntity npc, OtherPresenceState state) {
        this.npc = npc; this.state = state;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }
    private boolean safe() {
        return "other".equals(PersonaLab.role(npc)) && npc.isAlive() && !npc.isNoAi()
            && !npc.isHealing() && !npc.isSleeping() && !npc.isPassenger()
            && npc.getTarget() == null && npc.getHealth() >= 10
            && !npc.isOnFire() && !npc.isInWater() && !npc.isInLava() && !npc.isInWall()
            && npc.getUpwardEscapeTarget() == null;
    }
    @Override public boolean canUse() {
        if (!(npc.level() instanceof ServerLevel level) || npc.tickCount < nextAttempt || !safe()) return false;
        nextAttempt = npc.tickCount + 200;
        // Don't interrupt a physical resource/crafting episode mid-action.
        String task = npc.getCurrentAiState();
        if (!PlayerNpcEntity.AI_IDLE.equals(task) && !"ai.player_npc.looking_for_work".equals(task)) return false;
        var p = state.visiblePlayer(npc, level);
        focus = p != null ? p.position() : state.anchor(level);
        if (focus == null) return false;
        double distance = npc.position().distanceTo(focus);
        if (distance < 17 || distance > 64) return false;
        path = null;
        if (distance > 27) {
            if (!PlayerNpcAiWorkBudget.tryAcquireNavigationPathStart(npc)) return false;
            Vec3 toward = focus.subtract(npc.position());
            Vec3 flat = new Vec3(toward.x, 0, toward.z);
            if (flat.lengthSqr() < 1) return false;
            // Travel toward a remembered region, never directly to the player.
            Vec3 step = npc.position().add(flat.normalize().scale(Math.min(16, Math.max(0, flat.length() - 22))));
            BlockPos destination = BlockPos.containing(step);
            if (!level.hasChunkAt(destination)) return false;
            path = npc.getNavigation().createPath(destination, 2);
            if (path == null || !path.canReach()) return false;
        }
        return true;
    }
    @Override public void start() {
        until = npc.tickCount + 160;
        nextAttempt = npc.tickCount + 600 + npc.getRandom().nextInt(401);
        npc.setCurrentAiState("ai.player_npc.idle");
        npc.setCurrentAiDetail("WTY curiosity: observing region");
        if (path != null) {
            npc.getNavigation().moveTo(path, 0.9D);
            state.cloak(npc, (ServerLevel)npc.level(), "curiosity approach");
        } else npc.getNavigation().stop();
        PersonaLab.LOG.info("Other curiosity episode, moving={}", path != null);
    }
    @Override public boolean canContinueToUse() {
        if (!safe() || npc.tickCount >= until || focus == null) return false;
        var p = state.visiblePlayer(npc, (ServerLevel)npc.level());
        if (p != null && npc.distanceToSqr(p) < 17 * 17) return false;
        return path == null || !npc.getNavigation().isDone();
    }
    @Override public void tick() {
        var player = state.visiblePlayer(npc, (ServerLevel)npc.level());
        Vec3 look = player != null ? player.getEyePosition() : focus.add(0,1,0);
        npc.getLookControl().setLookAt(look.x, look.y, look.z, 25, 25);
    }
    @Override public void stop() {
        npc.getNavigation().stop();
        npc.setCurrentAiState(PlayerNpcEntity.AI_IDLE);
        npc.setCurrentAiDetail("");
        path = null; focus = null;
    }
}
