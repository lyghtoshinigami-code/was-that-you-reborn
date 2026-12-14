package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Persistent starter shelter project. Each placement consumes one actual carried block. */
final class PresenceHouseProject {
    private int nextSiteSearch,nextPlace,nextRoute,stalled,placed;
    private String phase="planning";
    private BlockPos target;
    private final java.util.Map<BlockPos,Integer> failedTargets=new java.util.HashMap<>();
    private Vec3 routeProgress;
    private int routeProgressAge;
    private String palette="";
    String status(){return phase+":"+placed+" palette="+palette;}
    void rejectTarget(int age){if(target!=null)failedTargets.put(target,age+400);target=null;routeProgress=null;stalled=0;}
    private static boolean material(ItemStack stack){
        if(!(stack.getItem() instanceof BlockItem item)||stack.isEmpty())return false;
        var s=item.getBlock().defaultBlockState();
        return s.is(BlockTags.PLANKS)||s.is(BlockTags.LOGS)||s.is(Blocks.COBBLESTONE)||s.is(Blocks.COBBLED_DEEPSLATE)||s.is(Blocks.STONE)||s.is(Blocks.DIRT);
    }
    int materialCount(OtherPresenceEntity b){
        int count=material(b.getMainHandItem())?b.getMainHandItem().getCount():0;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(material(inv.getItem(i)))count+=inv.getItem(i).getCount();
        return count;
    }
    private boolean pillar(BlockPos site,BlockPos q){return PresenceBuildingPalette.pillar(q.getX()-site.getX(),q.getY()-site.getY(),q.getZ()-site.getZ());}
    private String selectPalette(OtherPresenceEntity b,ServerLevel l,BlockPos site){
        var memory=PresenceMemory.get(l);
        if(!memory.houseWood().isEmpty())return memory.houseWood();
        var scores=new java.util.TreeMap<String,Integer>();
        // Preserve the dominant timber of a house already under construction.
        for(var q:design(site))if(l.hasChunkAt(q)&&memory.woodOrigin().house(l,q)){
            var state=l.getBlockState(q);String family=PresenceBuildingPalette.family(state);
            if(!family.isEmpty())scores.merge(family,12,Integer::sum);
        }
        var inv=b.recoveryInventory();
        for(int i=-1;i<inv.getContainerSize();i++){
            var stack=i<0?b.getMainHandItem():inv.getItem(i);
            if(!(stack.getItem() instanceof BlockItem item)||stack.isEmpty())continue;
            var state=item.getBlock().defaultBlockState();
            if(!state.is(BlockTags.LOGS)&&!state.is(BlockTags.PLANKS))continue;
            String family=PresenceBuildingPalette.family(state);
            if(!family.isEmpty()&&!family.equals("bamboo"))scores.merge(family,stack.getCount()*(state.is(BlockTags.LOGS)?3:1),Integer::sum);
        }
        String choice="";int best=0;
        for(var entry:scores.entrySet())if(entry.getValue()>best){best=entry.getValue();choice=entry.getKey();}
        if(!choice.isEmpty())memory.houseWood(choice);
        return choice;
    }
    String wantedWood(ServerLevel l){var memory=PresenceMemory.get(l);return memory.houseComplete(l)?"":memory.houseWood();}
    boolean needsPlanks(OtherPresenceEntity b,ServerLevel l){
        var site=PresenceMemory.get(l).houseSite(l);String wood=wantedWood(l);
        if(site==null||wood.isEmpty())return false;
        int remaining=0;for(var q:design(site))if(!pillar(site,q)&&l.hasChunkAt(q)&&l.getBlockState(q).isAir())remaining++;
        return remaining>countRole(b,wood,false);
    }
    private int countRole(OtherPresenceEntity b,String wood,boolean pillar){
        int count=PresenceBuildingPalette.matches(b.getMainHandItem(),wood,pillar)?b.getMainHandItem().getCount():0;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(PresenceBuildingPalette.matches(inv.getItem(i),wood,pillar))count+=inv.getItem(i).getCount();
        return count;
    }
    boolean canBuild(OtherPresenceEntity b,ServerLevel l){
        var site=PresenceMemory.get(l).houseSite(l);if(site==null)return false;
        palette=selectPalette(b,l,site);
        if(palette.isEmpty())return false;
        int posts=countRole(b,palette,true),boards=countRole(b,palette,false);
        for(var q:design(site))if(l.hasChunkAt(q)&&l.getBlockState(q).isAir()&&supported(l,q)&&(pillar(site,q)?posts:boards)>0)return true;
        return false;
    }
    boolean protects(ServerLevel l,BlockPos p){
        var site=PresenceMemory.get(l).houseSite(l);
        return site!=null&&Math.abs(p.getX()-site.getX())<=2&&Math.abs(p.getZ()-site.getZ())<=2&&p.getY()>=site.getY()-1&&p.getY()<=site.getY()+2;
    }
    private boolean validProject(ServerLevel l,BlockPos site){
        var memory=PresenceMemory.get(l);
        for(var q:design(site)){
            if(!l.hasChunkAt(q))continue;
            var state=l.getBlockState(q);
            if(!state.isAir()&&!memory.woodOrigin().house(l,q))return false;
            if(memory.woodOrigin().house(l,q)&&!memory.houseWood().isEmpty()&&!PresenceBuildingPalette.matches(state.getBlock(),memory.houseWood(),pillar(site,q)))return false;
        }
        // The interior must remain empty; trees and existing buildings are not foundations.
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<=1;y++){
            var q=site.offset(x,y,z);
            if(l.hasChunkAt(q)&&(l.getBlockState(q).is(BlockTags.LOGS)||l.getBlockState(q).is(BlockTags.LEAVES)))return false;
        }
        return true;
    }
    boolean wantsWork(OtherPresenceEntity b,ServerLevel l,int age){
        var memory=PresenceMemory.get(l);
        if(memory.houseComplete(l)){phase="complete";return false;}
        if(memory.houseSite(l)!=null){
            if(validProject(l,memory.houseSite(l)))return true;
            memory.abandonHouse(l);target=null;palette="";routeProgress=null;failedTargets.clear();nextSiteSearch=age+100;phase="site_obstructed";return false;
        }
        if(age<nextSiteSearch||materialCount(b)<16)return false;
        nextSiteSearch=age+200;
        var origin=b.blockPosition();
        BlockPos best=null;double bestScore=-Double.MAX_VALUE;int routed=0;
        for(int r=4;r<=16;r+=4)for(var d:Direction.Plane.HORIZONTAL)for(int y:new int[]{0,1,-1}){
            var p=origin.relative(d,r).above(y);
            if(!siteClear(l,p)||!b.visibleBlock(l,p))continue;
            double score=0;
            for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
                var floor=p.offset(x,-1,z);var foot=floor.above();
                if(!l.hasChunkAt(floor))continue;
                if(l.getBlockState(floor).isSolidRender(l,floor)&&l.getBlockState(foot).isAir())score+=1;
                if(!l.getFluidState(floor).isEmpty()||!l.getFluidState(foot).isEmpty())score-=4;
            }
            // Prefer a clearing, not the trunk or canopy of a tree.
            if(l.canSeeSky(p))score+=8;
            score-=r*.4;
            if(score<=bestScore||routed>=8)continue;
            routed++;
            var path=b.getNavigation().createPath(p,0);
            if(path==null||!path.canReach())continue;
            best=p.immutable();bestScore=score;
        }
        if(best==null)return false;
        memory.planHouse(l,best);palette=selectPalette(b,l,best);phase="site_selected";return true;
    }
    private boolean siteClear(ServerLevel l,BlockPos p){
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            var floor=p.offset(x,-1,z);
            if(!l.hasChunkAt(floor)||!l.getBlockState(floor).isSolidRender(l,floor)||PresenceWoodOrigin.wood(l.getBlockState(floor)))return false;
            for(int y=0;y<=4;y++){
                var q=p.offset(x,y,z);
                if(!l.hasChunkAt(q)||!l.getBlockState(q).isAir())return false;
            }
        }
        return true;
    }
    private static java.util.List<BlockPos> design(BlockPos site){
        var blocks=new java.util.ArrayList<BlockPos>();
        for(int y=0;y<2;y++)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            if(Math.abs(x)!=2&&Math.abs(z)!=2)continue;
            if(x==0&&z==2)continue; // two-block entrance
            blocks.add(site.offset(x,y,z));
        }
        // Roof from perimeter inward, with a real neighboring support.
        for(int ring=2;ring>=0;ring--)for(int x=-ring;x<=ring;x++)for(int z=-ring;z<=ring;z++)
            if(Math.max(Math.abs(x),Math.abs(z))==ring)blocks.add(site.offset(x,2,z));
        return blocks;
    }
    private boolean supported(ServerLevel l,BlockPos p){
        for(var d:Direction.values()){var q=p.relative(d);if(l.hasChunkAt(q)&&l.getBlockState(q).isSolidRender(l,q))return true;}
        return false;
    }
    private boolean chooseMaterial(OtherPresenceEntity b,boolean post){
        if(PresenceBuildingPalette.matches(b.getMainHandItem(),palette,post))return true;
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(PresenceBuildingPalette.matches(inv.getItem(i),palette,post)){
            var stack=inv.getItem(i);inv.setItem(i,b.getMainHandItem());b.setItemSlot(EquipmentSlot.MAINHAND,stack);return true;
        }
        return false;
    }
    int tick(OtherPresenceEntity b,ServerLevel l,int age){
        var memory=PresenceMemory.get(l);var site=memory.houseSite(l);
        if(site==null||memory.houseComplete(l)||!validProject(l,site))return -1;
        var design=design(site);
        failedTargets.entrySet().removeIf(x->x.getValue()<=age);
        placed=0;
        for(var q:design){if(!l.hasChunkAt(q)){phase="return_to_site";break;}if(memory.woodOrigin().house(l,q)&&PresenceBuildingPalette.matches(l.getBlockState(q).getBlock(),memory.houseWood(),pillar(site,q)))placed++;}
        if(placed==design.size()){memory.finishHouse(l,site);phase="complete";target=null;return 1;}
        palette=selectPalette(b,l,site);
        if(palette.isEmpty()){phase="needs_timber";return -1;}
        int posts=countRole(b,palette,true),boards=countRole(b,palette,false);
        if(target==null||!l.hasChunkAt(target)||!l.getBlockState(target).isAir()||(pillar(site,target)?posts:boards)==0){
            target=null;
            for(var q:design){if(!l.hasChunkAt(q)||!l.getBlockState(q).isAir()||!supported(l,q)||failedTargets.containsKey(q)||b.getBoundingBox().intersects(new AABB(q))||(pillar(site,q)?posts:boards)==0)continue;
                if(target==null||b.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))<b.getEyePosition().distanceToSqr(Vec3.atCenterOf(target)))target=q;
            }
        }
        if(target==null){phase="needs_material_or_route";routeProgress=null;return -1;}
        var q=target;
        if(routeProgress==null||routeProgress.distanceToSqr(b.position())>.16){routeProgress=b.position();routeProgressAge=age;}
        if(age-routeProgressAge>80){failedTargets.put(q,age+200);target=null;routeProgress=null;b.getNavigation().stop();phase="replan";return -1;}
        if(b.getEyePosition().distanceToSqr(Vec3.atCenterOf(q))<=16&&b.visibleBlock(l,q)&&!b.getBoundingBox().intersects(new AABB(q))&&l.getEntities(b,new AABB(q)).isEmpty()){
            if(age<nextPlace)return 0;
            if(!b.aimPlacement(l,q)){if(b.aimPending())return 0;failedTargets.put(q,age+200);target=null;routeProgress=null;return -1;}
            nextPlace=age+10;b.getNavigation().stop();
            if(!chooseMaterial(b,pillar(site,q))){target=null;return -1;}
            var stack=b.getMainHandItem();BlockState state=b.orientedPlacement(l,((BlockItem)stack.getItem()).getBlock().defaultBlockState(),q);
            if(!state.canSurvive(l,q)||!l.setBlockAndUpdate(q,state)){target=null;return -1;}
            memory.placedWood(l,q,true);
            b.swing(InteractionHand.MAIN_HAND);stack.shrink(1);b.recoveryInventory().setChanged();target=null;stalled=0;routeProgress=null;phase="building";return 1;
        }
        if(age>=nextRoute&&b.getNavigation().isDone()){
            nextRoute=age+20;boolean routed=false;
            for(int radius=1;radius<=3&&!routed;radius++)for(var d:Direction.Plane.HORIZONTAL){
                var stand=new BlockPos(q.getX(),site.getY(),q.getZ()).relative(d,radius);
                if(!OtherPresenceEvents.validGround(l,stand)||stand.equals(q))continue;
                var eye=Vec3.atBottomCenterOf(stand).add(0,b.getEyeHeight(),0);
                if(eye.distanceToSqr(Vec3.atCenterOf(q))>16)continue;
                var hit=l.clip(new net.minecraft.world.level.ClipContext(eye,Vec3.atCenterOf(q),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,b));
                if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS&&!hit.getBlockPos().equals(q))continue;
                var path=b.getNavigation().createPath(stand,0);
                if(path!=null&&path.canReach()&&b.getNavigation().moveTo(path,.9)){routed=true;stalled=0;break;}
            }
            if(!routed&&++stalled>=4){stalled=0;failedTargets.put(q,age+200);target=null;routeProgress=null;phase="replan";return -1;}
        }
        phase="approach";return 0;
    }
}
