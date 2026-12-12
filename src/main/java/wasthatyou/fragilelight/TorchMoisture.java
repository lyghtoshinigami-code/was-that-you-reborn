package wasthatyou.fragilelight;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.server.level.ServerLevel;

/** Moisture follows a portable torch stack, including a dropped stack. */
public final class TorchMoisture {
    private static final String LEGACY="wty_torch_moisture",KEY="wty_torch_moisture_v2",OUT="wty_torch_extinguished";
    private TorchMoisture(){}
    public static boolean torch(ItemStack s){return s.is(Items.TORCH);}
    private static int progress(ItemStack s){
        var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int value=tag.contains(KEY)?tag.getInt(KEY):Math.round(tag.getInt(LEGACY)*600f/45f);
        return Math.max(0,Math.min(FragileRules.MAX_MOISTURE,value));
    }
    private static int stage(ItemStack s){
        var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.getBoolean(OUT)&&progress(s)>0?3:FragileRules.moistureStage(progress(s));
    }
    public static boolean damp(ItemStack s){return progress(s)>0;}
    public static int light(ItemStack s){return FragileRules.light(stage(s));}
    /** Applies the existing extinguished state to the active torch stack, without consuming items. */
    public static ItemStack extinguish(ItemStack s){
        if(!torch(s)||light(s)==0)return s;
        var result=s.copy();
        var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.remove(LEGACY);tag.putInt(KEY,FragileRules.MAX_MOISTURE);tag.putBoolean(OUT,true);
        result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return result;
    }
    public static ItemStack update(ItemStack s,boolean wet,boolean heat){
        if(!torch(s))return s;
        int old=progress(s),next=FragileRules.moistureProgress(old,wet,heat);
        if(next==old)return s;
        var result=s.copy();var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int stage=FragileRules.torchStage(stage(s),next);
        tag.remove(LEGACY);
        if(next==0)tag.remove(KEY);else tag.putInt(KEY,next);
        if(stage==3)tag.putBoolean(OUT,true);else tag.remove(OUT);
        if(tag.isEmpty())result.remove(DataComponents.CUSTOM_DATA);else result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return result;
    }
    public static void placed(BlockPlaceContext context){
        if(!(context.getLevel() instanceof ServerLevel level)||!torch(context.getItemInHand()))return;
        var pos=context.getClickedPos();var state=level.getBlockState(pos);
        int stage=stage(context.getItemInHand());
        if(stage>0&&FragileBlocks.stage(state)==0)level.setBlock(pos,FragileBlocks.withStage(state,stage),3);
    }
}
