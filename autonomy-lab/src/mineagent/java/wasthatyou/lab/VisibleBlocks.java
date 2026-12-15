package wasthatyou.lab;

import com.mineagent.engine.MineAgentEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;

/** Conservative current line of sight, no world generation/chunk loads. */
public final class VisibleBlocks {
    private VisibleBlocks() {}
    public static boolean visible(Level level, BlockPos origin, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || !server.isLoaded(pos)) return false;
        ServerPlayer actor = null;
        double best = 4.0;
        for (var state : MineAgentEngine.allCompanions()) {
            ServerPlayer candidate = state.companion.serverPlayer();
            if (candidate.level() != level) continue;
            double d = candidate.blockPosition().distSqr(origin);
            if (d < best) { best = d; actor = candidate; }
        }
        if (actor == null) return false;
        Vec3 eye = actor.getEyePosition(), target = Vec3.atCenterOf(pos);
        if (eye.distanceToSqr(target) > 33.0 * 33.0) return false;
        // Check every chunk in the ray's bounding rectangle, not just endpoints.
        int minX = Math.min((int)Math.floor(eye.x), pos.getX()) >> 4;
        int maxX = Math.max((int)Math.floor(eye.x), pos.getX()) >> 4;
        int minZ = Math.min((int)Math.floor(eye.z), pos.getZ()) >> 4;
        int maxZ = Math.max((int)Math.floor(eye.z), pos.getZ()) >> 4;
        for(int x=minX;x<=maxX;x++) for(int z=minZ;z<=maxZ;z++)
            if(!server.hasChunkAt(new BlockPos(x<<4, pos.getY(), z<<4))) return false;
        // A center ray alone misses partially exposed blocks. Sample an
        // exposed face, without ever accepting a ray intercepted by a wall.
        for(Direction face:Direction.values()){
            BlockPos neighbor=pos.relative(face);
            if(!server.isLoaded(neighbor)||server.getBlockState(neighbor).canOcclude())continue;
            Vec3 sample=target.add(face.getStepX()*0.47,face.getStepY()*0.47,face.getStepZ()*0.47);
            if(firstHit(server,actor,eye,sample,pos)||firstHit(server,actor,eye,target,pos))return true;
        }
        return false;
    }
    private static boolean firstHit(ServerLevel server,ServerPlayer actor,Vec3 eye,Vec3 sample,BlockPos pos){
        var hit=server.clip(new ClipContext(eye,sample,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,actor));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(pos);
    }
}
