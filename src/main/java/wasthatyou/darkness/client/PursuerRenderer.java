package wasthatyou.darkness.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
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
}
