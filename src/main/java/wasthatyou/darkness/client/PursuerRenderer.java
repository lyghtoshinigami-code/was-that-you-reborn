package wasthatyou.darkness.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import wasthatyou.darkness.events.PursuerPresentation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import wasthatyou.darkness.events.ListeningEntity;

/** Pursuer V5.1: original exported rig and base texture. No emissive layer in DEAD SILENCE. */
final class PursuerRenderer extends GeoEntityRenderer<ListeningEntity> {
    private final PursuerMorphPlayer morphPlayer;
    PursuerRenderer(EntityRendererProvider.Context context){
        super(context,new PursuerModel());
        morphPlayer=new PursuerMorphPlayer(context);
        addRenderLayer(new PursuerEyesLayer(this));
        withScale(0.70f);
        shadowRadius=0.55f;
    }
    @Override public void render(ListeningEntity entity,float yaw,float partialTick,PoseStack poses,MultiBufferSource buffers,int light){
        withScale(0.70f);
        if(entity.transforming()){
            float seconds=Math.min(5.2f,(entity.morphAge()+partialTick)/20f);
            shadowRadius=seconds<3.78f?0.55f:0.25f;
            if(seconds<3.78f)super.render(entity,yaw,partialTick,poses,buffers,light);
            if(seconds>=3.42f)morphPlayer.render(entity,yaw,partialTick,seconds,poses,buffers,light);
            return;
        }
        // Preserve the full silhouette scale; the texture erodes into smoke.
        float visible=entity.repelling()?PursuerPresentation.visibleScale(entity.presentationRepelAge()+partialTick):1.0f;
        withScale(0.70f*(entity.repelling()?entity.getScale():1.0f));
        shadowRadius=0.55f*visible*(entity.repelling()?entity.getScale():1.0f);
        if(entity.testingLight())light=net.minecraft.client.renderer.LightTexture.pack(Math.max(9,net.minecraft.client.renderer.LightTexture.block(light)),net.minecraft.client.renderer.LightTexture.sky(light));
        super.render(entity,yaw,partialTick,poses,buffers,light);
        if(entity.repelling())PursuerAudio.recoil(net.minecraft.client.Minecraft.getInstance(),entity,true);
    }
}

