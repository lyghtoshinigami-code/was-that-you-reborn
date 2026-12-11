package wasthatyou.fragilelight;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.server.level.ServerLevel;

/** Moisture follows a portable torch stack, including a dropped stack. */
public final class TorchMoisture {
    private static final String KEY="wty_torch_moisture";
    private TorchMoisture(){}
    public static boolean torch(ItemStack s){return s.is(Items.TORCH);}
    private static int progress(ItemStack s){
        return Math.max(0,Math.min(3*FragileRules.STAGE_SECONDS,s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt(KEY)));
    }
    public static int light(ItemStack s){return FragileRules.light(FragileRules.moistureStage(progress(s)));}
    public static ItemStack update(ItemStack s,boolean wet,boolean heat){
        if(!torch(s))return s;
        int old=progress(s),next=FragileRules.moistureProgress(old,wet,heat);
        if(next==old)return s;
        var result=s.copy();var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(next==0)tag.remove(KEY);else tag.putInt(KEY,next);
        if(tag.isEmpty())result.remove(DataComponents.CUSTOM_DATA);else result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return result;
    }
    public static void placed(BlockPlaceContext context){
        if(!(context.getLevel() instanceof ServerLevel level)||!torch(context.getItemInHand()))return;
        var pos=context.getClickedPos();var state=level.getBlockState(pos);
        int stage=FragileRules.moistureStage(progress(context.getItemInHand()));
        if(stage>0&&FragileBlocks.stage(state)==0)level.setBlock(pos,FragileBlocks.withStage(state,stage),3);
    }
}
