package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local wheat cultivation; no fabricated items or forced crop growth. */
final class PresenceFarm {
    private BlockPos grass,soil;
    private int scanned=-1000,seedBefore=-1;
    void resetAttempt(){seedBefore=-1;}
    private static int seeds(OtherPresenceEntity b){
        int n=b.getMainHandItem().is(Items.WHEAT_SEEDS)?b.getMainHandItem().getCount():0;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(Items.WHEAT_SEEDS))n+=inv.getItem(i).getCount();
        return n;
    }
    private String dimension="";
    private final java.util.LinkedHashSet<BlockPos> planted=new java.util.LinkedHashSet<>();
    String status(){return "plots="+planted.size()+" soil="+soil;}
    boolean protects(ServerLevel l,BlockPos p){
        return dimension.equals(l.dimension().location().toString())&&(planted.contains(p)||planted.contains(p.above()));
    }
    private static boolean wet(ServerLevel l,BlockPos p){
        for(var q:BlockPos.betweenClosed(p.offset(-4,0,-4),p.offset(4,1,4))){
            if(l.hasChunkAt(q)&&l.getFluidState(q).is(FluidTags.WATER))return true;
        }
        return false;
    }
    private static boolean grass(ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p))return false;
        var s=l.getBlockState(p);return s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS);
    }
    private static boolean soil(ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p)||!l.hasChunkAt(p.above())||!l.getBlockState(p.above()).isAir()||!l.canSeeSky(p.above()))return false;
        var s=l.getBlockState(p);return (s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.FARMLAND))&&wet(l,p);
    }
    void survey(OtherPresenceEntity b,ServerLevel l,int age){
        String dim=l.dimension().location().toString();
        if(!dim.equals(dimension)){dimension=dim;planted.clear();soil=grass=null;scanned=-1000;}
        if(age-scanned<40)return;
        scanned=age;grass=soil=null;
        planted.removeIf(p->l.hasChunkAt(p)&&!l.getBlockState(p).is(Blocks.WHEAT));
        if(planted.size()>=12)return;
        double bestGrass=Double.MAX_VALUE,bestSoil=Double.MAX_VALUE;
        var origin=b.blockPosition();
        var home=PresenceMemory.get(l).home(l);
        for(var q:BlockPos.betweenClosed(origin.offset(-6,-2,-6),origin.offset(6,2,6))){
            if(!l.hasChunkAt(q))continue;
            double distance=b.distanceToSqr(Vec3.atCenterOf(q));
            if(distance<bestGrass&&grass(l,q)&&b.visibleBlock(l,q)){grass=q.immutable();bestGrass=distance;}
            if(distance>=bestSoil||home!=null&&q.distSqr(home)>144||!b.mayRecoverBreak(l,q)||!b.visibleBlock(l,q)||!soil(l,q))continue;
            soil=q.immutable();bestSoil=distance;
        }
    }
    boolean hasGrass(){return grass!=null;}
    boolean hasPlot(){return soil!=null;}
    boolean full(){return planted.size()>=12;}
    private static ItemStack equip(OtherPresenceEntity b,java.util.function.Predicate<ItemStack> test){
        var hand=b.getMainHandItem();if(test.test(hand))return hand;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(!test.test(stack))continue;
            b.setItemSlot(EquipmentSlot.MAINHAND,stack);inv.setItem(i,hand);inv.setChanged();return stack;
        }
        return ItemStack.EMPTY;
    }
    private static boolean approach(OtherPresenceEntity b,ServerLevel l,BlockPos target,int age){
        b.lookAtPoint(Vec3.atCenterOf(target));
        if(!b.getNavigation().isDone())return true;
        if(age%10!=0)return true;
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL)for(int dy:new int[]{0,1,-1}){
            var q=target.relative(d).above(dy);
            if(!OtherPresenceEvents.validGround(l,q)||q.equals(target.above()))continue;
            var path=b.getNavigation().createPath(q,0);
            if(path!=null&&path.canReach()&&b.getNavigation().moveTo(path,.8))return true;
        }
        return false;
    }
    int tick(OtherPresenceEntity b,ServerLevel l,int age,PresenceKnowledge step){
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return -1;
        if(step==PresenceKnowledge.SEEDS&&seedBefore>=0){int before=seedBefore;seedBefore=-1;return seeds(b)>before?1:-1;}
        var q=step==PresenceKnowledge.SEEDS?grass:soil;
        if(q==null||!l.hasChunkAt(q))return -1;
        if(step==PresenceKnowledge.SEEDS?!grass(l,q):!soil(l,q))return -1;
        if(b.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))>16)return approach(b,l,q,age)?0:-1;
        b.getNavigation().stop();
        if(!b.aimBlock(l,q))return b.aimPending()?0:-1;
        if(step==PresenceKnowledge.SEEDS){
            int before=seeds(b);
            if(!l.destroyBlock(q,true,b))return -1;
            seedBefore=before;b.swing(InteractionHand.MAIN_HAND);b.rememberDrop(q);grass=null;return 0;
        }
        if(b.getBoundingBox().intersects(new AABB(q.above()))||!l.getEntities(b,new AABB(q.above())).isEmpty())return -1;
        if(!l.getBlockState(q).is(Blocks.FARMLAND)){
            if(!b.mayRecoverBreak(l,q))return -1;
            var hoe=equip(b,x->x.getItem() instanceof HoeItem);
            if(hoe.isEmpty()||!l.setBlockAndUpdate(q,Blocks.FARMLAND.defaultBlockState()))return -1;
            hoe.hurtAndBreak(1,b,EquipmentSlot.MAINHAND);b.swing(InteractionHand.MAIN_HAND);return 0;
        }
        var seed=equip(b,x->x.is(Items.WHEAT_SEEDS));
        if(seed.isEmpty())return -1;
        var crop=Blocks.WHEAT.defaultBlockState();
        if(!crop.canSurvive(l,q.above())||!l.setBlockAndUpdate(q.above(),crop))return -1;
        seed.shrink(1);b.recoveryInventory().setChanged();b.swing(InteractionHand.MAIN_HAND);
        planted.add(q.above().immutable());soil=null;return 1;
    }
}
