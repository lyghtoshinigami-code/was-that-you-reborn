package wasthatyou.darkness.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A coherent starter-house palette, not a restriction on general block use. */
final class PresenceBuildingPalette {
    private PresenceBuildingPalette(){}
    static String family(BlockState state){return family(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());}
    static String family(String id){
        for(String suffix:new String[]{"_planks","_log","_wood","_stem","_hyphae"}){
            if(id.endsWith(suffix)){
                String name=id.substring(0,id.length()-suffix.length());
                if(name.startsWith("stripped_"))name=name.substring(9);
                return name;
            }
        }
        return "";
    }
    static boolean matches(ItemStack stack,String wood,boolean pillar){
        if(stack.isEmpty()||!(stack.getItem() instanceof BlockItem item))return false;
        return matches(item.getBlock(),wood,pillar);
    }
    static boolean matches(Block block,String wood,boolean pillar){
        String id=BuiltInRegistries.BLOCK.getKey(block).getPath();
        return !wood.isEmpty()&&id.equals(wood+(pillar?(wood.equals("crimson")||wood.equals("warped")?"_stem":"_log"):"_planks"));
    }
    static boolean pillar(int x,int y,int z){return y<2&&Math.abs(x)==2&&Math.abs(z)==2;}
}
