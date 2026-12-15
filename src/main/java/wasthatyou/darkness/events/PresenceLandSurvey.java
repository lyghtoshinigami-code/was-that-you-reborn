package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.function.Predicate;

/** Local terrain constraints only. No resource or ore lookup. */
final class PresenceLandSurvey {
    private PresenceLandSurvey(){}
    private static boolean wet(ServerLevel l,BlockPos q){
        return l.hasChunkAt(q)&&l.getFluidState(q).is(FluidTags.WATER);
    }
    private static boolean surfaceWater(ServerLevel l,BlockPos q){
        if(!l.hasChunkAt(q))return true;
        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q.getX(),q.getZ());
        return wet(l,new BlockPos(q.getX(),y-1,q.getZ()));
    }
    static boolean dryFooting(ServerLevel l,BlockPos q){
        return OtherPresenceEvents.validGround(l,q)&&l.getFluidState(q).isEmpty()&&l.getFluidState(q.above()).isEmpty();
    }
    static boolean accept(ServerLevel l,BlockPos origin,BlockPos target){
        if(!l.hasChunkAt(target)||!l.getFluidState(target).isEmpty()||!l.getFluidState(target.above()).isEmpty())return false;
        // Underground exploration is not constrained by the ocean above it.
        if(origin.getY()<l.getSeaLevel()-4||!l.canSeeSky(origin.above()))return true;
        if(surfaceWater(l,target))return false;
        int dx=target.getX()-origin.getX(),dz=target.getZ()-origin.getZ();
        int steps=Math.max(Math.abs(dx),Math.abs(dz)),run=0;
        for(int i=1;i<=steps;i++){
            var q=origin.offset((int)Math.round(dx*i/(double)steps),0,(int)Math.round(dz*i/(double)steps));
            if(!l.hasChunkAt(q))return false;
            run=surfaceWater(l,q)?run+1:0;
            // Allow narrow water crossings, reject long open-water survey legs.
            if(run>=5)return false;
        }
        return true;
    }
    static BlockPos nearbyShore(ServerLevel l,BlockPos origin,Predicate<BlockPos> rejected){
        BlockPos best=null;double distance=Double.MAX_VALUE;
        for(int dx=-16;dx<=16;dx+=2)for(int dz=-16;dz<=16;dz+=2){
            if(dx*dx+dz*dz>256)continue;
            var q=origin.offset(dx,0,dz);
            if(!l.hasChunkAt(q))continue;
            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q.getX(),q.getZ());
            if(Math.abs(y-origin.getY())>4)continue;
            q=new BlockPos(q.getX(),y,q.getZ());
            if(!dryFooting(l,q)||rejected.test(q))continue;
            double d=origin.distSqr(q);
            if(d<distance){best=q;distance=d;}
        }
        return best;
    }
}
