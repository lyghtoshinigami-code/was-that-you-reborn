package wasthatyou.darkness.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import wasthatyou.darkness.events.PursuerPresentation;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import wasthatyou.darkness.events.ListeningEntity;

/** Pursuer V5.1: original exported rig and base texture. No emissive layer in DEAD SILENCE. */
final class PursuerRenderer extends GeoEntityRenderer<ListeningEntity> {
    PursuerRenderer(EntityRendererProvider.Context context){
        super(context,new DefaultedEntityGeoModel<ListeningEntity>(ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer")));
        withScale(0.70f);
        shadowRadius=0.55f;
    }
    @Override public void render(ListeningEntity entity,float yaw,float partialTick,PoseStack poses,MultiBufferSource buffers,int light){
        // Hold the full authored recoil, then contract the silhouette into the smoke.
        float visible=entity.repelling()?PursuerPresentation.visibleScale(entity.repulsionAge()+partialTick):1.0f;
        withScale(0.70f*Math.max(0.005f,visible));
        shadowRadius=0.55f*visible;
        super.render(entity,yaw,partialTick,poses,buffers,light);
    }
}

