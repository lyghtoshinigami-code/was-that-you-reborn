package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Runs only at the existing WORK controller's goal boundary.
 * Recovery is a timed physical break followed by the existing DROPS controller.
 * Unknown legacy ownership is never permission to dismantle a station. */
final class PresencePortableStations {
    private BlockPos target;
    private Item pending;
    private int countBefore,started,progress,retryAt;
    private String status="idle",dimension="";
    boolean pendingTable(){return pending==Items.CRAFTING_TABLE;}
    boolean pendingFurnace(){return pending==Items.FURNACE;}
    String status(){return status;}
    boolean busy(){return target!=null||pending!=null;}
    int progress(){return progress;}
    void pause(OtherPresenceEntity b,ServerLevel l){
        if(target!=null)l.destroyBlockProgress(b.getId(),target,-1);
        progress=0;
    }
    private static int count(OtherPresenceEntity b,Item item){
        int n=b.getMainHandItem().is(item)?b.getMainHandItem().getCount():0;
        if(b.getOffhandItem().is(item))n+=b.getOffhandItem().getCount();
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(item))n+=inv.getItem(i).getCount();
        return n;
    }
    private static boolean capacity(OtherPresenceEntity b,Item item){
        var inv=b.recoveryInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(stack.isEmpty()||stack.is(item)&&stack.getCount()<stack.getMaxStackSize())return true;
        }
        return false;
    }
    private static boolean permanent(ServerLevel l,BlockPos q){
        var home=PresenceMemory.get(l).houseSite(l);
        return home!=null&&q.distSqr(home)<=36;
    }
    private static boolean eligible(OtherPresenceEntity b,ServerLevel l,BlockPos q,boolean furnace){
        if(q==null||!l.hasChunkAt(q)||!l.getWorldBorder().isWithinBounds(q))return false;
        if(b.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(q).inflate(0,.1,0)))return false;
        var memory=PresenceMemory.get(l);
        boolean owned=furnace?memory.ownsFurnace(l,q):memory.ownsTable(l,q);
        boolean valid=furnace?l.getBlockEntity(q) instanceof FurnaceBlockEntity:l.getBlockState(q).is(Blocks.CRAFTING_TABLE);
        boolean busy=false;
        if(furnace&&l.getBlockEntity(q) instanceof FurnaceBlockEntity f)busy=!f.getItem(0).isEmpty()||!f.getItem(2).isEmpty();
        return PresenceStability.canPack(owned,permanent(l,q),true,valid,busy,capacity(b,furnace?Items.FURNACE:Items.CRAFTING_TABLE));
    }
    private boolean fail(OtherPresenceEntity b,ServerLevel l,int age,String why){
        pause(b,l);target=null;retryAt=age+160;status=why;b.getNavigation().stop();return false;
    }
    // Settle any old recovery without starting a new break. Packing must be an explicit future relocation action.
    void settle(OtherPresenceEntity b,ServerLevel l,int age){
        if(target!=null){pause(b,l);target=null;b.getNavigation().stop();}
        if(pending!=null){status=count(b,pending)>countBefore?"recovered":"pickup_not_confirmed";pending=null;}
        else status="worksite_retained";
        retryAt=age;
    }
    boolean beforeDeparture(OtherPresenceEntity b,ServerLevel l,int age,String goal){
        return beforeDeparture(b,l,age,goal,false);
    }
    boolean beforeDeparture(OtherPresenceEntity b,ServerLevel l,int age,String goal,boolean foodCommitment){
        String dim=l.dimension().location().toString();
        if(!dim.equals(dimension)){dimension=dim;target=null;pending=null;progress=0;retryAt=age;}
        if(pending!=null){
            boolean ok=count(b,pending)>countBefore;
            status=ok?"recovered":"pickup_not_confirmed";pending=null;retryAt=age;
            return true;
        }
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return fail(b,l,age,"permission");
        if(target==null){
            if(age<retryAt||!PresenceStability.departure(goal))return false;
            var mem=PresenceMemory.get(l);var table=mem.workTable(l);var furnace=mem.workFurnace(l);
            if(eligible(b,l,table,false)&&b.distanceToSqr(Vec3.atCenterOf(table))<=144){target=table;}
            else if(PresenceStationCommitment.canPackForGoal(goal,foodCommitment)&&eligible(b,l,furnace,true)&&b.distanceToSqr(Vec3.atCenterOf(furnace))<=144){target=furnace;}
            else return false;
            started=age;progress=0;
        }
        boolean furnace=PresenceMemory.get(l).ownsFurnace(l,target);
        if(furnace&&!PresenceStationCommitment.canPackForGoal(goal,foodCommitment))return fail(b,l,age,"station_reserved_for_food");
        if(age-started>240||!eligible(b,l,target,furnace))return fail(b,l,age,"recovery_deferred");
        var q=target;var at=Vec3.atCenterOf(q);
        status="recovering_"+(furnace?"furnace":"table");
        if(b.getEyePosition().distanceToSqr(at)>16||!b.visibleBlock(l,q)){
            pause(b,l);
            b.lookAtPoint(at);
            if(!b.getNavigation().isDone())return true;
            if(age%10!=0)return true;
            for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL)for(int dy:new int[]{0,1,-1}){
                var stand=q.relative(d).above(dy);
                if(!OtherPresenceEvents.validGround(l,stand))continue;
                var path=b.getNavigation().createPath(stand,0);
                if(path!=null&&path.canReach()&&b.getNavigation().moveTo(path,.85))return true;
            }
            return fail(b,l,age,"station_route_blocked");
        }
        b.getNavigation().stop();
        var state=l.getBlockState(q);
        if(progress==0)b.equipForTerrain(l,state);
        if(!b.aimBlock(l,q)){pause(b,l);return b.aimPending()||fail(b,l,age,"station_aim_blocked");}
        var tool=b.getMainHandItem();
        boolean harvest=!state.requiresCorrectToolForDrops()||tool.isCorrectToolForDrops(state);
        if(!harvest)return fail(b,l,age,"station_tool_missing");
        int ticks=PresenceActionRules.breakTicks(state.getDestroySpeed(l,q),tool.getDestroySpeed(state),harvest,b.onGround(),b.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
        if(ticks>240)return fail(b,l,age,"station_break_too_slow");
        if(progress%6==0)b.swing(InteractionHand.MAIN_HAND);
        l.destroyBlockProgress(b.getId(),q,Math.min(9,progress*10/Math.max(1,ticks)));
        if(++progress<ticks)return true;
        var item=furnace?Items.FURNACE:Items.CRAFTING_TABLE;int before=count(b,item);
        var be=l.getBlockEntity(q);
        pause(b,l);
        if(!l.destroyBlock(q,false,b))return fail(b,l,age,"station_break_rejected");
        Block.dropResources(state,l,q,be,b,tool);
        if(tool.getDestroySpeed(state)>1)tool.hurtAndBreak(1,b,EquipmentSlot.MAINHAND);
        PresenceMemory.get(l).invalidateStation(l,q);
        b.rememberDrop(q);target=null;pending=item;countBefore=before;status="awaiting_station_pickup";return true;
    }
}
