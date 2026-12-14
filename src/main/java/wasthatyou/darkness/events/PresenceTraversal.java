package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local alternatives to ordinary navigation. Never changes velocity, gravity or fall damage. */
final class PresenceTraversal {
    enum Mode { GAP, DROP, WATER, TOWER }
    record Plan(Mode mode,BlockPos target,int height){}
    private Plan plan;
    private BlockPos pillar;
    private int started,stepAt,failedUntil,placed;
    private boolean launched;
    private BlockPos failedTarget;
    String status(){return plan==null?"idle":plan.mode()+"->"+plan.target()+" placed="+placed;}
    boolean active(){return plan!=null;}
    boolean sprint(){return plan!=null&&plan.mode()==Mode.GAP;}
    private static boolean loaded(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&p.getY()>=l.getMinBuildHeight()&&p.getY()<l.getMaxBuildHeight();}
    private static boolean empty(ServerLevel l,BlockPos p){return loaded(l,p)&&l.getBlockState(p).getCollisionShape(l,p).isEmpty();}
    private static boolean water(ServerLevel l,BlockPos p){return loaded(l,p)&&l.getFluidState(p).is(FluidTags.WATER);}
    private static boolean hazardous(ServerLevel l,BlockPos p){
        if(!loaded(l,p))return true;
        var s=l.getBlockState(p);
        return l.getFluidState(p).is(FluidTags.LAVA)||s.is(Blocks.MAGMA_BLOCK)||s.is(Blocks.CACTUS)||s.is(Blocks.FIRE)||s.is(Blocks.SOUL_FIRE)||s.is(Blocks.POWDER_SNOW)||s.is(Blocks.CAMPFIRE)||s.is(Blocks.SOUL_CAMPFIRE);
    }
    private static boolean clearAt(OtherPresenceEntity b,ServerLevel l,Vec3 p){
        var box=b.getBoundingBox().move(p.subtract(b.position()));
        return loaded(l,BlockPos.containing(p))&&l.noCollision(b,box);
    }
    private static boolean material(ItemStack x){
        return PresenceEngineering.material(x);
    }
    private static int blocks(OtherPresenceEntity b){
        int n=material(b.getMainHandItem())?b.getMainHandItem().getCount():0;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i)))n+=inv.getItem(i).getCount();
        return n;
    }
    private static boolean equip(OtherPresenceEntity b){
        if(material(b.getMainHandItem()))return true;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i))){
            var old=b.getMainHandItem();b.setItemSlot(EquipmentSlot.MAINHAND,inv.getItem(i));inv.setItem(i,old);inv.setChanged();return true;
        }
        return false;
    }
    Plan evaluate(OtherPresenceEntity b,ServerLevel l,BlockPos q,int age){
        if(!b.onGround()||b.isInWater()||b.isInLava()||!loaded(l,q)||!l.getWorldBorder().isWithinBounds(q)||hazardous(l,q)||hazardous(l,q.below()))return null;
        if(age<failedUntil&&failedTarget!=null&&failedTarget.distSqr(q)<4)return null;
        var to=Vec3.atBottomCenterOf(q);var delta=to.subtract(b.position());double horizontal=Math.sqrt(delta.horizontalDistanceSqr());
        boolean wet=water(l,q)&&water(l,q.below())&&empty(l,q)&&empty(l,q.above());
        boolean solid=OtherPresenceEvents.validGround(l,q)&&l.getFluidState(q).isEmpty();
        if((wet||solid)&&horizontal>=.65&&horizontal<=3.6&&delta.y<=0&&PresenceTraversalRules.acceptDrop(-delta.y,wet,b.getHealth())){
            boolean clear=true;
            // Check the departure corridor and the landing column, not a diagonal through rock.
            for(double t=.2;t<=1.01;t+=.2){
                var p=b.position().add(delta.x*t,0,delta.z*t);
                if(!clearAt(b,l,p)){clear=false;break;}
            }
            for(int y=q.getY();clear&&y<=b.blockPosition().getY();y++){
                var p=new BlockPos(q.getX(),y,q.getZ());
                if(!empty(l,p)||hazardous(l,p)){clear=false;break;}
            }
            if(clear&&delta.y<=-2)return new Plan(wet?Mode.WATER:Mode.DROP,q.immutable(),0);
        }
        if(solid&&PresenceTraversalRules.acceptGap(horizontal,delta.y)&&b.getHealth()>6&&b.combatLit(l)){
            boolean gap=false,clear=true;
            for(double t=.2;t<.99;t+=.2){
                var p=b.position().add(delta.x*t,0,delta.z*t);
                if(empty(l,BlockPos.containing(p).below()))gap=true;
                if(!clearAt(b,l,p.add(0,1,0))){clear=false;break;}
            }
            if(gap&&clear&&clearAt(b,l,b.position().add(0,1,0)))return new Plan(Mode.GAP,q.immutable(),0);
        }
        int height=q.getY()-b.blockPosition().getY();
        if(solid&&horizontal<=2.0&&horizontal>=.6&&PresenceTraversalRules.acceptTower(height,blocks(b))&&l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            var base=b.blockPosition();
            for(int y=0;y<=height+2;y++)if(!empty(l,base.above(y))||!l.getFluidState(base.above(y)).isEmpty())return null;
            return new Plan(Mode.TOWER,q.immutable(),height);
        }
        return null;
    }
    private int nextSweep;
    Plan nearby(OtherPresenceEntity b,ServerLevel l,int age,boolean descending){
        Plan best=null;double score=-Double.MAX_VALUE;
        var origin=b.blockPosition();
        int[] heights=descending?new int[]{-2,-3,-4,-5,-6,-8,-12,-16,0}:new int[]{0,1,2,-2,3,-3,4,-4,5,-5,6,8};
        int sweep=nextSweep++;
        for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
            if(dx==0&&dz==0)continue;
            int start=Math.floorMod(dx*7+dz+sweep*2,heights.length);
            for(int i=0;i<2;i++){
                int dy=heights[(start+i)%heights.length];
                var q=origin.offset(dx,dy,dz);var p=evaluate(b,l,q,age);if(p==null)continue;
                double v=(descending?-dy*1.2:Math.abs(dy)*.2)+(p.mode()==Mode.WATER?4:p.mode()==Mode.GAP?3:0)-origin.distSqr(q)*.025;
                if(v>score){score=v;best=p;}
            }
        }
        return best;
    }
    boolean start(OtherPresenceEntity b,Plan chosen,int age){
        if(chosen==null)return false;
        b.getNavigation().stop();plan=chosen;started=age;stepAt=age;placed=0;pillar=null;launched=false;
        OtherPresenceConfig.log("TRAVERSAL "+status());return true;
    }
    void cancel(OtherPresenceEntity b){if(plan!=null&&b.getMoveControl() instanceof PresenceMoveControl c)c.clearInput();plan=null;pillar=null;launched=false;}
    private void finish(OtherPresenceEntity b,ServerLevel l,int age,boolean ok){
        var name=plan.mode().name().toLowerCase(java.util.Locale.ROOT);
        PresenceMemory.get(l).learnTactic("traversal_"+name+(ok?"_success":"_failed"));
        if(!ok){failedTarget=plan.target();failedUntil=age+300;}
        cancel(b);
    }
    boolean tick(OtherPresenceEntity b,ServerLevel l,int age){
        if(plan==null)return false;
        var to=Vec3.atBottomCenterOf(plan.target());var delta=to.subtract(b.position());
        if(age-started>220||b.isInLava()||!loaded(l,plan.target())||hazardous(l,plan.target())
                ||hazardous(l,plan.target().below())||!l.getWorldBorder().isWithinBounds(plan.target())
                ||plan.mode()==Mode.WATER&&(!water(l,plan.target())||!water(l,plan.target().below()))
                ||plan.mode()!=Mode.WATER&&!OtherPresenceEvents.validGround(l,plan.target())){finish(b,l,age,false);return false;}
        if(delta.horizontalDistanceSqr()<.64&&Math.abs(delta.y)<1.0&&(b.onGround()||b.isInWater())){finish(b,l,age,true);return false;}
        if(plan.mode()==Mode.TOWER&&placed<plan.height()){
            var base=b.blockPosition();
            if(pillar==null){
                if(!b.onGround())return true;
                if(!equip(b)||!empty(l,base)||!empty(l,base.above(2))||!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){finish(b,l,age,false);return false;}
                b.getNavigation().stop();b.setSprinting(false);b.lookAtPoint(Vec3.atCenterOf(base.below()));pillar=base.immutable();stepAt=age;b.getJumpControl().jump();return true;
            }
            b.lookAtPoint(Vec3.atCenterOf(pillar.below()));
            if(age-stepAt>22){finish(b,l,age,false);return false;}
            if(b.getY()>=pillar.getY()+1.0&&l.getBlockState(pillar).isAir()&&l.getEntities(b,new AABB(pillar)).isEmpty()&&material(b.getMainHandItem())){
                if(!PresenceEngineering.place(b,l,pillar)){
                    if(!b.aimPending())finish(b,l,age,false);
                    return true;
                }
                placed++;pillar=null;
            }
            return true;
        }
        b.lookAtPoint(to.add(0,1,0));
        if(delta.horizontalDistanceSqr()>.12){
            b.getMoveControl().setWantedPosition(to.x,b.getY(),to.z,1.0);
        }else if(b.getMoveControl() instanceof PresenceMoveControl c)c.clearInput();
        if(plan.mode()==Mode.GAP&&!launched&&b.onGround()){
            b.setSprinting(true);b.getJumpControl().jump();launched=true;
        }
        if(plan.mode()==Mode.TOWER&&b.onGround()&&!launched&&delta.y>.35){b.getJumpControl().jump();launched=true;}
        if(plan.mode()==Mode.WATER&&b.isInWater()&&delta.horizontalDistanceSqr()<1){finish(b,l,age,true);return false;}
        return true;
    }
}
