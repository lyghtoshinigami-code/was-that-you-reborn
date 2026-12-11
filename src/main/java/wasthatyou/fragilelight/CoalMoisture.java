package wasthatyou.fragilelight;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class CoalMoisture {
    private static final String KEY="wty_drying";
    private static Item wetCoal,wetCharcoal;
    private CoalMoisture(){}
    static void initialize(){
        wetCoal=Registry.register(BuiltInRegistries.ITEM,FragileBlocks.id("wet_coal"),new Item(new Item.Properties()));
        wetCharcoal=Registry.register(BuiltInRegistries.ITEM,FragileBlocks.id("wet_charcoal"),new Item(new Item.Properties()));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(ServerPlayer p:server.getPlayerList().getPlayers()){
                if(!RebornAdvancements.eligible(p)||p.serverLevel().getGameTime()%20!=0)continue;
                var inventory=p.getInventory();
                boolean wet=p.isInWater()||p.serverLevel().isRainingAt(BlockPos.containing(p.getEyePosition()));
                Boolean heat=null;
                for(int i=0;i<inventory.getContainerSize();i++){
                    ItemStack stack=inventory.getItem(i);
                    boolean torch=TorchMoisture.torch(stack);
                    if(!coal(stack)&&!torch)continue;
                    if(!wet&&(isWet(stack)||torch)&&heat==null)heat=nearHeat(p.serverLevel(),p.blockPosition());
                    ItemStack next=torch?TorchMoisture.update(stack,wet,Boolean.TRUE.equals(heat)):update(stack,wet,Boolean.TRUE.equals(heat));
                    if(next!=stack){
                        inventory.setItem(i,next);
                        if(isWet(stack)&&!isWet(next))RebornAdvancements.award(p,"a_little_warmer");
                    }
                }
            }
        });
    }
    private static boolean isWet(ItemStack s){return s.is(wetCoal)||s.is(wetCharcoal);}
    private static boolean coal(ItemStack s){return s.is(Items.COAL)||s.is(Items.CHARCOAL)||isWet(s);}
    private static ItemStack update(ItemStack s,boolean wet,boolean heat){
        if(!coal(s))return s;
        if(!isWet(s)){
            if(!wet)return s;
            return s.transmuteCopy(s.is(Items.COAL)?wetCoal:wetCharcoal,s.getCount());
        }
        CompoundTag tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int old=tag.getInt(KEY),next=FragileRules.dryProgress(old,wet,heat);
        if(old==next)return s;
        ItemStack result=next>=FragileRules.DRY_SECONDS
                ?s.transmuteCopy(s.is(wetCoal)?Items.COAL:Items.CHARCOAL,s.getCount()):s.copy();
        if(next==0||next>=FragileRules.DRY_SECONDS)tag.remove(KEY);else tag.putInt(KEY,next);
        if(tag.isEmpty())result.remove(DataComponents.CUSTOM_DATA);else result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return result;
    }
    public static void droppedTick(ItemEntity entity){
        if(!(entity.level() instanceof ServerLevel level)||!entity.isAlive()||entity.tickCount%20!=0)return;
        ItemStack old=entity.getItem();boolean torch=TorchMoisture.torch(old);if(!coal(old)&&!torch)return;
        boolean wet=entity.isInWater()||level.isRainingAt(entity.blockPosition());
        boolean heat=!wet&&(isWet(old)||torch)&&nearHeat(level,entity.blockPosition());
        ItemStack next=torch?TorchMoisture.update(old,wet,heat):update(old,wet,heat);
        if(next!=old){
            entity.setItem(next);
            if(isWet(old)&&!isWet(next)){
                if(entity.getOwner() instanceof ServerPlayer p&&RebornAdvancements.eligible(p))
                    RebornAdvancements.award(p,"a_little_warmer");
                else RebornAdvancements.witness(level,entity.blockPosition(),"a_little_warmer");
            }
        }
    }
    private static boolean nearHeat(ServerLevel l,BlockPos center){
        for(BlockPos pos:BlockPos.betweenClosed(center.offset(-2,-2,-2),center.offset(2,2,2))){
            if(!l.hasChunkAt(pos))continue;
            var s=l.getBlockState(pos);
            if(s.is(Blocks.FIRE)||s.is(Blocks.SOUL_FIRE)||s.is(Blocks.LAVA))return true;
            if((s.is(Blocks.CAMPFIRE)||s.is(Blocks.SOUL_CAMPFIRE)||s.is(Blocks.FURNACE)
                    ||s.is(Blocks.BLAST_FURNACE)||s.is(Blocks.SMOKER))
                    &&s.hasProperty(BlockStateProperties.LIT)&&s.getValue(BlockStateProperties.LIT))return true;
        }
        return false;
    }
}
