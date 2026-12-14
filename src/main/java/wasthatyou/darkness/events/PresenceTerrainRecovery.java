package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Terrain-specific recovery. No teleportation, free items or destructive downward digging. */
final class PresenceTerrainRecovery {
    private Vec3 anchor;
    private int since,nextCheck,retry,pillarUntil,breakTicks;
    private net.minecraft.world.level.block.state.BlockState breakingState;
    private boolean active;
    private int pillarFailures,exitUntil;
    void cancel(OtherPresenceEntity b,ServerLevel l){clearBreak(b,l);active=false;pillar=null;stair=null;exitUntil=0;}
    private BlockPos pillar,breaking;
    private Direction stair;
    String status(){return active?"escaping":"monitoring";}
    int workProgress(){return breakTicks;}
    void requestProbe(OtherPresenceEntity b,int age){anchor=b.position();since=age-100;nextCheck=age;retry=age;exitUntil=0;}
    private static boolean air(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.getBlockState(p).getCollisionShape(l,p).isEmpty()&&l.getFluidState(p).isEmpty();
    }
    private static boolean material(ItemStack stack){
        return PresenceEngineering.material(stack);
    }
    private Path exit(OtherPresenceEntity b,ServerLevel l){
        var origin=b.blockPosition();
        boolean enclosed=!l.canSeeSky(origin);
        int attempts=0;
        for(int r=1;r<=5;r++)for(var d:Direction.Plane.HORIZONTAL)for(int y:new int[]{1,2,3,0,-1}){
            var p=origin.relative(d,r).above(y);
            if(!OtherPresenceEvents.validGround(l,p)||!air(l,p)||enclosed&&y<=0&&!l.canSeeSky(p))continue;
            if(++attempts>8)return null;
            var path=b.getNavigation().createPath(p,0);
            if(path!=null&&path.canReach()&&path.getNodeCount()>1)return path;
        }
        return null;
    }
    private boolean diggable(OtherPresenceEntity b,ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p))return false;
        var home=PresenceMemory.get(l).home(l);
        if(home!=null&&Math.abs(p.getX()-home.getX())<=5&&Math.abs(p.getZ()-home.getZ())<=5&&Math.abs(p.getY()-home.getY())<=3)return false;
        return PresenceEngineering.removable(b,l,p);
    }
    private void clearBreak(OtherPresenceEntity b,ServerLevel l){
        if(breaking!=null)l.destroyBlockProgress(b.getId(),breaking,-1);
        breaking=null;breakingState=null;breakTicks=0;
    }
    private void equip(OtherPresenceEntity b,int slot){
        var inv=b.recoveryInventory();var stack=inv.getItem(slot);
        inv.setItem(slot,b.getMainHandItem());b.setItemSlot(EquipmentSlot.MAINHAND,stack);
    }
    private boolean digStair(OtherPresenceEntity b,ServerLevel l){
        var origin=b.blockPosition();
        if(stair==null){
            int best=-1;
            for(var d:Direction.Plane.HORIZONTAL){
                var floor=origin.relative(d);var foot=floor.above();var head=foot.above();
                if(!l.hasChunkAt(floor)||!l.getBlockState(floor).isSolidRender(l,floor))continue;
                if(!(air(l,foot)||diggable(b,l,foot))||!(air(l,head)||diggable(b,l,head))||!(air(l,head.above())||diggable(b,l,head.above())))continue;
                int score=(air(l,foot)?2:0)+(air(l,head)?2:0)+(air(l,head.above())?1:0);
                if(score>best){best=score;stair=d;}
            }
        }
        if(stair==null)return false;
        var foot=origin.relative(stair).above();var head=foot.above();
        if(!PresenceEngineering.safeFloor(l,foot.below())){clearBreak(b,l);stair=null;return false;}
        if(air(l,foot)&&air(l,head)&&air(l,head.above())){
            clearBreak(b,l);stair=null;
            var path=b.getNavigation().createPath(foot,0);
            return path!=null&&path.canReach()&&b.getNavigation().moveTo(path,1.0);
        }
        var target=!air(l,head)?head:!air(l,foot)?foot:head.above();
        if(!diggable(b,l,target)||!b.visibleBlock(l,target)){clearBreak(b,l);stair=null;return false;}
        var state=l.getBlockState(target);
        if(!target.equals(breaking)||breakingState!=state){clearBreak(b,l);breaking=target;breakingState=state;}
        if(breakTicks==0){
            b.equipForTerrain(l,state);
        }
        b.getNavigation().stop();if(!b.aimBlock(l,target)){if(breakTicks>0)clearBreak(b,l);return b.aimPending();}
        if(breakTicks%6==0)b.swingBlock();
        var tool=b.getMainHandItem();
        boolean harvest=!state.requiresCorrectToolForDrops()||tool.isCorrectToolForDrops(state);
        if(!harvest){clearBreak(b,l);return false;}
        int needed=PresenceActionRules.breakTicks(state.getDestroySpeed(l,target),tool.getDestroySpeed(state),true,
            b.onGround(),b.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
        l.destroyBlockProgress(b.getId(),target,Math.min(9,breakTicks*10/needed));
        if(++breakTicks>=needed){
            clearBreak(b,l);
            if(!l.destroyBlock(target,false,b)){stair=null;return false;}
            PresenceMemory.get(l).removedWood(l,target);
            if(harvest)Block.dropResources(state,l,target,null,b,tool);
            if(tool.getDestroySpeed(state)>1)tool.hurtAndBreak(1,b,EquipmentSlot.MAINHAND);
        }
        return true;
    }
    boolean wantsControl(OtherPresenceEntity b,ServerLevel l,int age){
        if(active||exitUntil>age&&!b.getNavigation().isDone())return true;
        if(anchor==null||anchor.distanceToSqr(b.position())>1||!b.recoveryMayProbe()){
            anchor=b.position();since=age;return false;
        }
        return age>=retry&&age>=nextCheck&&age-since>=100&&b.onGround()&&!b.isInWater()&&!b.isInLava()
            &&l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }
    boolean tick(OtherPresenceEntity b,ServerLevel l,int age){
        if(anchor==null||anchor.distanceToSqr(b.position())>1){anchor=b.position();since=age;}
        if(exitUntil>age&&!b.getNavigation().isDone())return true;
        if(!active&&!b.recoveryMayProbe()){anchor=b.position();since=age;return false;}
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            clearBreak(b,l);active=false;pillar=null;return false;
        }
        if(!active){
            if(age<retry||age<nextCheck||age-since<100||!b.onGround()||b.isInWater()||b.isInLava())return false;
            nextCheck=age+100;
            var escape=exit(b,l);
            if(escape!=null){if(!l.canSeeSky(b.blockPosition())&&b.getNavigation().moveTo(escape,1.0)){exitUntil=age+100;return true;}return false;}
            b.interruptForRecovery(l);active=true;stair=null;
            PresenceMemory.get(l).learnTactic("terrain_trapped");
            OtherPresenceConfig.log("RECOVERY trapped at "+b.blockPosition());
        }
        if(pillar!=null){
            if(age>=pillarUntil){pillar=null;pillarFailures++;retry=age+20;return true;}
            if(b.getY()>=pillar.getY()+1.0&&l.getBlockState(pillar).isAir()&&material(b.getMainHandItem())&&l.getEntities(b,new AABB(pillar)).isEmpty()){
                if(PresenceEngineering.place(b,l,pillar)){
                    pillarFailures=0;PresenceMemory.get(l).learnTactic("pillar_escape");
                }else if(b.aimPending())return true;
                else pillarFailures++;
                pillar=null;retry=age+15;
            }
            return true;
        }
        if(!b.onGround()||age<retry)return true;
        if(breaking==null){
            var path=exit(b,l);
            if(path!=null&&b.getNavigation().moveTo(path,1.0)){
                active=false;stair=null;anchor=b.position();since=age;retry=age+100;exitUntil=age+100;pillarFailures=0;
                PresenceMemory.get(l).learnTactic("terrain_escape_route");OtherPresenceConfig.log("RECOVERY exit route found");return true;
            }
        }
        var base=b.blockPosition();
        if(pillarFailures<2&&l.getBlockState(base).isAir()&&air(l,base.above())&&air(l,base.above(2))){
            if(!material(b.getMainHandItem())){
                var inv=b.recoveryInventory();
                for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i))){equip(b,i);break;}
            }
            if(material(b.getMainHandItem())){
                clearBreak(b,l);stair=null;b.getNavigation().stop();pillar=base;pillarUntil=age+20;
                b.getJumpControl().jump();b.lookAtPoint(Vec3.atCenterOf(base));return true;
            }
        }
        if(digStair(b,l))return true;
        clearBreak(b,l);active=false;stair=null;retry=age+100;since=age;pillarFailures=0;
        OtherPresenceConfig.log("RECOVERY no viable route at "+base);return false;
    }
}
