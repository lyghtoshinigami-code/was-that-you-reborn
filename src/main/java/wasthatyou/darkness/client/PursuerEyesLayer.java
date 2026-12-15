package wasthatyou.darkness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import wasthatyou.darkness.events.ListeningEntity;

/** Fullbright eye pixels only; no light source, block updates or dynamic-light registration. */
final class PursuerEyesLayer extends GeoRenderLayer<ListeningEntity> {
    private static final ResourceLocation MASK=ResourceLocation.fromNamespaceAndPath("was-that-you","textures/entity/pursuer_emissive.png");
    private static final ResourceLocation V9_MASK=ResourceLocation.fromNamespaceAndPath("was-that-you","textures/entity/pursuer_v9_emissive.png");
    private static final ResourceLocation V10_MASK=ResourceLocation.fromNamespaceAndPath("was-that-you","textures/entity/pursuer_v10_emissive.png");
    PursuerEyesLayer(GeoRenderer<ListeningEntity> renderer){super(renderer);}
    @Override public void render(PoseStack pose,ListeningEntity mob,BakedGeoModel model,RenderType original,
            MultiBufferSource buffers,VertexConsumer buffer,float partialTick,int light,int overlay){
        float intensity=mob.eyeIntensity(partialTick);
        if(intensity<=0||EncounterClient.visualEncounter(mob.blockPosition())==2)return;
        RenderType type=RenderType.eyes(mob.v10Preview()?V10_MASK:mob.v9Preview()?V9_MASK:MASK);
        int value=Math.round(intensity*255);
        int color=0xff000000|(value<<16)|(value<<8)|value;
        getRenderer().reRender(model,pose,buffers,mob,type,buffers.getBuffer(type),partialTick,LightTexture.FULL_BRIGHT,overlay,color);
    }
}
