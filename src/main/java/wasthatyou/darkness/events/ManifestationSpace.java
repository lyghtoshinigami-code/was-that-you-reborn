package wasthatyou.darkness.events;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/** Conservative envelope for the authored lateral extraction; never loads chunks. */
final class ManifestationSpace {
    private ManifestationSpace(){}
    static boolean clear(ServerLevel level,ListeningEntity mob){
        AABB box=mob.getBoundingBox().inflate(2.1,0,2.1);
        for(int x=(int)Math.floor(box.minX);x<=Math.floor(box.maxX);x++)
            for(int z=(int)Math.floor(box.minZ);z<=Math.floor(box.maxZ);z++){
                BlockPos at=BlockPos.containing(x,mob.getY(),z);
                if(!level.hasChunkAt(at))return false;
            }
        var ground=mob.blockPosition().below();
        return level.getBlockState(ground).isSolidRender(level,ground)
            &&level.noCollision(mob,box)&&!level.containsAnyLiquid(box);
    }
}
