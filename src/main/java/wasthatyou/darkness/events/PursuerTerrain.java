package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.tags.FluidTags;

/** One terrain clearance policy for the native A*, direct steering, and recovery.
 * Entity collisions remain handled by vanilla movement, not treated as permanent walls.
 */
final class PursuerTerrain {
    private PursuerTerrain(){}
    private static AABB body(ListeningEntity mob,Vec3 feet){
        return mob.getBoundingBox().move(feet.subtract(mob.position()));
    }
    static boolean loaded(ListeningEntity mob,Vec3 feet){
        AABB box=body(mob,feet);
        int y=Mth.floor(box.minY);
        if(y<mob.level().getMinBuildHeight()||box.maxY>mob.level().getMaxBuildHeight())return false;
        for(double x:new double[]{box.minX+0.001,box.maxX-0.001})
            for(double z:new double[]{box.minZ+0.001,box.maxZ-0.001})
                if(!mob.level().hasChunkAt(BlockPos.containing(x,y,z)))return false;
        return true;
    }
    static Vec3 groundPoint(ListeningEntity mob,Vec3 point){
        if(!loaded(mob,point))return point;
        BlockPos at=BlockPos.containing(point);
        if(mob.level().getFluidState(at).is(FluidTags.WATER))return point;
        // Match the native ground-navigation floor height on slabs and stairs.
        return new Vec3(point.x,WalkNodeEvaluator.getFloorLevel(mob.level(),at),point.z);
    }
    static boolean clear(ListeningEntity mob,Vec3 feet){
        if(!loaded(mob,feet))return false;
        AABB box=body(mob,feet).deflate(0.001);
        if(mob.level().getBlockCollisions(mob,box).iterator().hasNext())return false;
        for(int x=Mth.floor(box.minX);x<=Mth.floor(box.maxX);x++)
            for(int z=Mth.floor(box.minZ);z<=Mth.floor(box.maxZ);z++)
                for(int y=Mth.floor(box.minY);y<=Mth.floor(box.maxY);y++)
                    if(mob.level().getFluidState(new BlockPos(x,y,z)).is(FluidTags.LAVA))return false;
        return true;
    }
    static boolean supported(ListeningEntity mob,Vec3 feet){
        return loaded(mob,feet)&&mob.level().getBlockCollisions(mob,body(mob,feet).deflate(0.001).move(0,-0.12,0)).iterator().hasNext();
    }
    static boolean stable(ListeningEntity mob,Vec3 feet){
        if(!clear(mob,feet)||!supported(mob,feet))return false;
        double r=Math.max(0.1,mob.getBbWidth()*0.5-0.15);
        // Four actual support patches under the broad footprint, including slabs.
        for(double x:new double[]{-r,r})for(double z:new double[]{-r,r}){
            double px=feet.x+x,pz=feet.z+z;
            AABB patch=new AABB(px-0.05,feet.y-0.16,pz-0.05,px+0.05,feet.y,pz+0.05);
            if(mob.level().getFluidState(BlockPos.containing(px,feet.y-0.08,pz)).is(FluidTags.LAVA)
                    ||!mob.level().getBlockCollisions(mob,patch).iterator().hasNext())return false;
        }
        return true;
    }
    /** Search real floors around the requested altitude on the native footprint grid.
     * Every candidate is a body center, never a one-block-wide player waypoint. */
    static java.util.List<Vec3> floors(ListeningEntity mob,Vec3 desired,int maxBelow,int maxAbove){
        double offset=PursuerNavigationSize.nodeOffset(mob.getBbWidth());
        double x=Math.round(desired.x-offset)+offset,z=Math.round(desired.z-offset)+offset;
        int y=Mth.floor(desired.y);
        var result=new java.util.ArrayList<Vec3>();
        for(int delta:PursuerRoutePolicy.floorOffsets(maxBelow,maxAbove)){
            Vec3 node=new Vec3(x,y+delta,z);
            if(!loaded(mob,node))continue;
            Vec3 feet=groundPoint(mob,node);
            // Do not mistake an empty vertical shaft for a floor.
            if(Math.abs(feet.y-node.y)>1.0||!clear(mob,feet)||!supported(mob,feet))continue;
            if(result.stream().noneMatch(previous->previous.distanceToSqr(feet)<0.01))result.add(feet);
            if(result.size()>=2)break;
        }
        return result;
    }
    static boolean flatClear(ListeningEntity mob,Vec3 from,Vec3 to,boolean requireSupport){
        if(Math.abs(from.y-to.y)>0.05)return false;
        int count=Math.max(1,(int)Math.ceil(from.distanceTo(to)/0.35));
        for(int i=1;i<=count;i++){
            Vec3 at=from.lerp(to,i/(double)count);
            if(!clear(mob,at)||requireSupport&&!supported(mob,at))return false;
        }
        return true;
    }
}
