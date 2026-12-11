package wasthatyou.fragilelight.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class FragileLightClient implements ClientModInitializer {
    @Override public void onInitializeClient(){
        for(int i=1;i<=3;i++){
            for(String name:new String[]{"damp_torch_","damp_wall_torch_"}){
                var block=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("was-that-you",name+i));
                BlockRenderLayerMap.INSTANCE.putBlock(block,RenderType.cutout());
            }
        }
    }
}
