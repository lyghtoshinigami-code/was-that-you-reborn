package wasthatyou.lab.smartnpc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Conservative first-test residence heuristic: an actual respawn bed in a covered, walled room.
 * Does not generate chunks or search for houses across the world. */
public final class PlayerResidence {
    private PlayerResidence() {}
    public static boolean established(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            BlockPos bed = p.getRespawnPosition();
            if (bed == null || !level.dimension().equals(p.getRespawnDimension())
                    || !level.hasChunkAt(bed) || !level.getBlockState(bed).is(BlockTags.BEDS)) continue;
            if (sheltered(level, bed)) return true;
        }
        return false;
    }
    private static boolean wall(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        BlockState s = level.getBlockState(pos);
        return s.getBlock() instanceof DoorBlock || !s.getCollisionShape(level, pos).isEmpty();
    }
    private static boolean sheltered(ServerLevel level, BlockPos bed) {
        // Require cover near the bed and a boundary in each cardinal direction.
        boolean roof = false;
        for (int y = 2; y <= 6; y++) {
            BlockPos pos = bed.above(y);
            if (wall(level, pos)) { roof = true; break; }
        }
        if (!roof) return false;
        int sides = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int n = 1; n <= 10; n++) {
                BlockPos pos = bed.relative(d, n);
                if (!level.hasChunkAt(pos)) break;
                if (wall(level, pos) && wall(level, pos.above())) { sides++; break; }
            }
        }
        // One open entrance is tolerated.
        return sides >= 3;
    }
}
