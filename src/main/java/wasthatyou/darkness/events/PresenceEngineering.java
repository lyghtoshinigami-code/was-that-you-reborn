package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local repairs for an observed, unreachable destination. Never edits a distant route.
 * Tunnels advance one walkable cell at a time. Bridges extend only from a hittable face. */
final class PresenceEngineering {
    enum Kind { DETOUR, CLEAR, TUNNEL, STAIR, FILL, BRIDGE, PILLAR, CROSS }
    record Cost(Kind kind,int materials,int ticks,int risk,int gain) {
        int net(){return ticks+materials*30+risk*20-10*gain;}
    }
    static Cost best(List<Cost> options,int blocks,boolean permitted,int priorFailures) {
        return options.stream().filter(c->c.materials>=0&&c.materials<=blocks&&c.ticks>0&&c.risk>=0&&c.risk<=4
                &&c.gain>0&&(permitted||c.kind==Kind.DETOUR||c.kind==Kind.CROSS))
            .min(Comparator.comparingInt((Cost c)->c.net()+(c.kind==Kind.DETOUR?0:Math.clamp(priorFailures,0,5)*10))
                .thenComparing(Cost::kind)).orElse(null);
    }
    private record Option(Cost cost,BlockPos foot,BlockPos fill,Path path,PresenceTraversal.Plan crossing){}
    private Option current;
    private BlockPos failed,breaking;
    private BlockState original;
    private int since,until,work,retry;
    private String last="idle";
    boolean active(){return current!=null;}
    String status(){return current==null?last:current.cost.kind+" work="+work;}
    private static boolean loaded(ServerLevel l,BlockPos q){
        return !l.isOutsideBuildHeight(q)&&l.hasChunkAt(q)&&l.getWorldBorder().isWithinBounds(q);
    }
    private static boolean clear(ServerLevel l,BlockPos q){
        return loaded(l,q)&&l.getBlockState(q).isAir()&&l.getFluidState(q).isEmpty();
    }
    static boolean safeFloor(ServerLevel l,BlockPos q){
        if(!loaded(l,q))return false;
        var s=l.getBlockState(q);
        return s.isFaceSturdy(l,q,Direction.UP)&&s.getFluidState().isEmpty()&&!s.is(Blocks.MAGMA_BLOCK)
            &&!s.is(Blocks.CACTUS)&&!s.is(Blocks.CAMPFIRE)&&!s.is(Blocks.SOUL_CAMPFIRE)
            &&!s.is(Blocks.POWDER_SNOW)&&!(s.getBlock() instanceof FallingBlock);
    }
    static boolean material(ItemStack stack) {
        if(stack.isEmpty()||!(stack.getItem() instanceof BlockItem block))return false;
        var state=block.getBlock().defaultBlockState();
        return state.is(Blocks.DIRT)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.COBBLED_DEEPSLATE)
            ||state.is(Blocks.STONE)||state.is(BlockTags.PLANKS);
    }
    private static int blocks(OtherPresenceEntity b){
        int count=material(b.getMainHandItem())?b.getMainHandItem().getCount():0;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i)))count+=inv.getItem(i).getCount();
        return count;
    }
    private static void equip(OtherPresenceEntity b,int slot){
        var inv=b.recoveryInventory();
        var old=b.getMainHandItem();b.setItemSlot(EquipmentSlot.MAINHAND,inv.getItem(slot));
        inv.setItem(slot,old);inv.setChanged();
    }
    static boolean place(OtherPresenceEntity b,ServerLevel l,BlockPos q){
        if(!b.trainingActive()||!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)||!clear(l,q)
                ||b.getBoundingBox().intersects(new AABB(q))||!l.getEntities(b,new AABB(q)).isEmpty()
                ||b.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))>20.25||!b.aimPlacement(l,q))return false;
        if(!material(b.getMainHandItem())){
            var inv=b.recoveryInventory();
            for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i))){equip(b,i);break;}
        }
        var held=b.getMainHandItem();
        if(!material(held))return false;
        var state=b.orientedPlacement(l,((BlockItem)held.getItem()).getBlock().defaultBlockState(),q);
        if(!state.canSurvive(l,q)||!l.isUnobstructed(state,q,net.minecraft.world.phys.shapes.CollisionContext.of(b))
                ||!l.setBlockAndUpdate(q,state))return false;
        held.shrink(1);b.recoveryInventory().setChanged();b.swing(InteractionHand.MAIN_HAND);
        PresenceMemory.get(l).placedWood(l,q,false);
        return true;
    }
    static boolean removable(OtherPresenceEntity b,ServerLevel l,BlockPos p){
        if(!loaded(l,p)||!b.mayRecoverBreak(l,p))return false;
        var s=l.getBlockState(p);
        if(s.hasBlockEntity()||s.getBlock() instanceof FallingBlock||!s.getFluidState().isEmpty()
                ||!(s.is(BlockTags.BASE_STONE_OVERWORLD)||s.is(BlockTags.DIRT)||s.is(BlockTags.LEAVES)
                ||s.is(Blocks.IRON_ORE)||s.is(Blocks.DEEPSLATE_IRON_ORE)||s.is(Blocks.COAL_ORE)||s.is(Blocks.DEEPSLATE_COAL_ORE)
                ||s.is(Blocks.DIAMOND_ORE)||s.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                ||s.is(Blocks.VINE)||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)))return false;
        for(var d:Direction.values()){
            var q=p.relative(d);
            if(!loaded(l,q)||!l.getFluidState(q).isEmpty()||d==Direction.UP&&l.getBlockState(q).getBlock() instanceof FallingBlock)
                return false;
        }
        return true;
    }

    private static int estimate(OtherPresenceEntity b,ServerLevel l,BlockPos p){
        var state=l.getBlockState(p);
        float speed=b.getMainHandItem().getDestroySpeed(state);
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)speed=Math.max(speed,inv.getItem(i).getDestroySpeed(state));
        return PresenceActionRules.breakTicks(state.getDestroySpeed(l,p),speed,true,true,false);
    }

    boolean plan(OtherPresenceEntity b,ServerLevel l,BlockPos target,int age,PresenceTraversal traversal){
        if(!b.soloActive()||active()||traversal.active()||!b.onGround()||b.isInWater()||b.isInLava()
                ||!b.combatLit(l)||age<retry||!loaded(l,target))return false;
        retry=age+15;
        var origin=b.blockPosition();
        if(target.equals(failed)&&age<until)return false;
        var opts=new ArrayList<Option>();
        int budget=blocks(b);
        boolean permitted=l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        int base=target.distManhattan(origin);
        if(base==0)return false;
        var cross=traversal.evaluate(b,l,target,age);
        if(cross!=null){
            boolean tower=cross.mode()==PresenceTraversal.Mode.TOWER;
            opts.add(new Option(new Cost(tower?Kind.PILLAR:Kind.CROSS,tower?cross.height():0,
                tower?cross.height()*18:20,tower?2:3,base),target,null,null,cross));
        }
        // At most four cardinal detours. No path queries inside an unbounded flood fill.
        for(var dir:Direction.Plane.HORIZONTAL){
            var side=origin.relative(dir);
            var via=side.relative(Direction.getNearest(target.getX()-side.getX(),0,target.getZ()-side.getZ()));
            if(!via.equals(origin)&&loaded(l,via)&&safeFloor(l,via.below())&&OtherPresenceEvents.validGround(l,via)
                    &&via.distSqr(target)<origin.distSqr(target)&&b.visibleBlock(l,via)){
                var path=b.getNavigation().createPath(via,0);
                if(path!=null&&path.canReach()&&path.getNodeCount()>1)
                    opts.add(new Option(new Cost(Kind.DETOUR,0,path.getNodeCount()*5,0,1),via,null,path,null));
            }
            if(!permitted||!loaded(l,side)||side.distManhattan(target)>=base||side.equals(target)&&!l.getBlockState(target).isAir())continue;
            for(int dy:new int[]{0,1,-1}){
                var foot=side.above(dy);int gain=base-foot.distManhattan(target);
                if(gain<=0||!loaded(l,foot.above())||!safeFloor(l,foot.below()))continue;
                int changes=0,ticks=0;
                boolean safe=true;
                for(var q:List.of(foot.above(),foot)){
                    if(clear(l,q))continue;
                    if(!removable(b,l,q)||!b.visibleBlock(l,q)){safe=false;break;}
                    changes++;ticks+=estimate(b,l,q);
                }
                if(!safe||ticks>200||changes==0||dy>0&&!clear(l,origin.above(2)))continue;
                var kind=dy!=0?Kind.STAIR:changes==2?Kind.TUNNEL:Kind.CLEAR;
                opts.add(new Option(new Cost(kind,0,12+ticks,changes,gain),foot,null,null,null));
            }
            if(budget==0||!clear(l,side)||!clear(l,side.above())||!b.visibleBlock(l,side))continue;
            var gap=side.below();
            if(!clear(l,gap))continue;
            if(safeFloor(l,gap.below()))
                opts.add(new Option(new Cost(Kind.FILL,1,18,1,1),side,gap,null,null));
            else for(int span=1;span<=Math.min(3,budget);span++){
                var far=gap.relative(dir,span);
                if(safeFloor(l,far)){
                    // Build from the far lip back to the body. No placement into unsupported air.
                    opts.add(new Option(new Cost(Kind.BRIDGE,span,span*22,3,span),side,far.relative(dir.getOpposite()),null,null));
                    break;
                }
                if(!clear(l,far)||!clear(l,far.above())||!clear(l,far.above(2)))break;
            }
        }
        var memory=PresenceMemory.get(l);
        var cost=best(opts.stream().map(Option::cost).toList(),budget,permitted,
            memory.tactic("engineering_failed")-memory.tactic("engineering_success"));
        if(cost==null){failed=target;until=age+80;return false;}
        var choice=opts.stream().filter(o->o.cost==cost).findFirst().orElseThrow();
        if(choice.crossing!=null)return traversal.start(b,choice.crossing,age);
        if(choice.path!=null&&!b.getNavigation().moveTo(choice.path,.8))return false;
        if(choice.path==null)b.getNavigation().stop();
        current=choice;since=age;destination=target.immutable();walking=choice.path!=null;
        return true;
    }
    private BlockPos destination;
    private boolean walking;
    private void resetWork(OtherPresenceEntity b,ServerLevel l){
        if(breaking!=null)l.destroyBlockProgress(b.getId(),breaking,-1);
        breaking=null;original=null;work=0;
    }
    void cancel(OtherPresenceEntity b,ServerLevel l){
        resetWork(b,l);current=null;walking=false;
    }
    private void finish(OtherPresenceEntity b,ServerLevel l,int tick,boolean success){
        last=current.cost.kind+(success?"_success":"_failed");
        PresenceMemory.get(l).learnTactic(success?"engineering_success":"engineering_failed");
        if(!success){failed=destination;until=tick+160;}
        b.getNavigation().stop();cancel(b,l);
    }
    void tick(OtherPresenceEntity b,ServerLevel l,int age){
        if(current==null)return;
        var foot=current.foot;
        if(age-since>260||!loaded(l,foot)||b.isInLava()){finish(b,l,age,false);return;}
        if(walking){
            if(b.onGround()&&b.distanceToSqr(Vec3.atBottomCenterOf(foot))<.8)finish(b,l,age,true);
            else if(b.getNavigation().isDone())finish(b,l,age,false);
            return;
        }
        if(!b.onGround()||!b.combatLit(l)||!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            finish(b,l,age,false);return;
        }
        if(current.fill!=null&&!safeFloor(l,foot.below())){
            var q=current.fill;
            if(!place(b,l,q)){if(!b.aimPending())finish(b,l,age,false);return;}
            int dx=Integer.signum(foot.getX()-q.getX()),dz=Integer.signum(foot.getZ()-q.getZ());
            current=new Option(current.cost,foot,q.offset(dx,0,dz),null,null);
            return;
        }
        if(!safeFloor(l,foot.below())){finish(b,l,age,false);return;}
        for(var q:List.of(foot.above(),foot)){
            if(clear(l,q))continue;
            if(current.fill!=null||!removable(b,l,q)||!b.visibleBlock(l,q)){finish(b,l,age,false);return;}
            var state=l.getBlockState(q);
            if(!q.equals(breaking)||original!=state){
                resetWork(b,l);breaking=q;original=state;b.equipForTerrain(l,state);
            }
            if(!b.aimBlock(l,q)){resetWork(b,l);if(!b.aimPending())finish(b,l,age,false);return;}
            var tool=b.getMainHandItem();
            if(state.requiresCorrectToolForDrops()&&!tool.isCorrectToolForDrops(state)){finish(b,l,age,false);return;}
            int needed=PresenceActionRules.breakTicks(state.getDestroySpeed(l,q),tool.getDestroySpeed(state),true,
                b.onGround(),b.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
            if(work%6==0)b.swingBlock();
            l.destroyBlockProgress(b.getId(),q,Math.min(9,work*10/needed));
            if(++work>=needed){
                resetWork(b,l);
                if(!l.destroyBlock(q,false,b)){finish(b,l,age,false);return;}
                Block.dropResources(state,l,q,null,b,tool);
                if(tool.getDestroySpeed(state)>1)tool.hurtAndBreak(1,b,EquipmentSlot.MAINHAND);
            }
            return;
        }
        var path=b.getNavigation().createPath(foot,0);
        if(path==null||!path.canReach()||!b.getNavigation().moveTo(path,.8)){finish(b,l,age,false);return;}
        walking=true;
    }
}
