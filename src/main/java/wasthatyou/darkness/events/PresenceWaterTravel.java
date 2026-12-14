package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** Surface swimming recovery: use vanilla buoyancy, local inputs, real banks.
 * No teleport, infinite breath, velocity injection or underwater mining. */
final class PresenceWaterTravel {
    private BlockPos shore;
    private int retry,selected,failedUntil;
    private BlockPos failed;
    String status(){return shore==null?"idle":"shore="+shore;}
    boolean needs(OtherPresenceEntity b){
        return b.isInWater()&&(b.getAirSupply()<80||shore!=null||b.getNavigation().isDone());
    }
    void reset(){shore=null;retry=0;}
    void tick(OtherPresenceEntity b,ServerLevel l,int age){
        if(!b.isInWater()){reset();return;}
        b.setSprinting(false);b.setShiftKeyDown(false);
        b.getJumpControl().jump();
        if(shore!=null&&(!OtherPresenceEvents.validGround(l,shore)||age-selected>180)){
            failed=shore;failedUntil=age+200;shore=null;retry=age;
        }
        if(shore==null&&age>=retry){
            retry=age+20;
            var at=b.blockPosition();double best=Double.MAX_VALUE;
            for(int r=1;r<=8;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
                for(int dy:new int[]{0,1,2,-1}){
                    var q=at.offset(dx,dy,dz);
                    if(!OtherPresenceEvents.validGround(l,q)||!l.getFluidState(q).isEmpty()||!PresenceEngineering.safeFloor(l,q.below())
                        ||failed!=null&&age<failedUntil&&q.distSqr(failed)<4)continue;
                    var target=Vec3.atBottomCenterOf(q);
                    var hit=l.clip(new net.minecraft.world.level.ClipContext(b.getEyePosition(),target.add(0,.8,0),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,b));
                    if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)continue;
                    double score=b.distanceToSqr(target)+Math.max(0,dy)*3;
                    if(score<best){shore=q.immutable();best=score;selected=age;}
                }
                if(shore!=null&&best<r*r)break;
            }
            if(shore!=null){
                var path=b.getNavigation().createPath(shore,0);
                if(path!=null&&path.canReach())b.getNavigation().moveTo(path,1.0);
            }
        }
        if(shore==null)return; // keep surfacing; recheck after buoyancy has raised the body
        var at=Vec3.atBottomCenterOf(shore);
        b.lookAtPoint(at.add(0,1,0));
        if(b.getNavigation().isDone())b.getMoveControl().setWantedPosition(at.x,at.y,at.z,1.0);
    }
}
