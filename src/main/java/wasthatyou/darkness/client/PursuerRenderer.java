package wasthatyou.darkness.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.GeoBone;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import wasthatyou.darkness.events.PursuerPresentation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import wasthatyou.darkness.events.ListeningEntity;

/** Pursuer V5.1: original exported rig and base texture. No emissive layer in DEAD SILENCE. */
final class PursuerRenderer extends GeoEntityRenderer<ListeningEntity> {
    private final PursuerGroundContactIK contact = new PursuerGroundContactIK();
    private final PursuerMorphPlayer morphPlayer;
    PursuerRenderer(EntityRendererProvider.Context context){
        super(context,new PursuerModel());
        morphPlayer=new PursuerMorphPlayer(context);
        addRenderLayer(new PursuerEyesLayer(this));
        withScale(0.70f);
        shadowRadius=0.55f;
    }
    @Override public void render(ListeningEntity entity,float yaw,float partialTick,PoseStack poses,MultiBufferSource buffers,int light){
        contact.begin(entity, getInstanceId(entity), partialTick);
        try {
            renderBody(entity, yaw, partialTick, poses, buffers, light);
        } finally {
            contact.end(poses, buffers);
        }
    }

    // The first root is visited after handleAnimations and before any cubes are submitted.
    @Override public void renderRecursively(PoseStack poses, ListeningEntity mob, GeoBone bone, RenderType type,
            MultiBufferSource buffers, VertexConsumer vertices, boolean reRender, float partial, int light,
            int overlay, int colour) {
        if (!reRender && contact.pending())
            contact.evaluate(mob, (PursuerModel)getGeoModel(), entityRenderTranslations, modelRenderTranslations, partial);
        var viewer=net.minecraft.client.Minecraft.getInstance().player;
        if(viewer!=null&&mob.grabPlayer()==viewer.getId()&&mob.grabScene()==wasthatyou.darkness.events.PostGrab.BLACKOUT
                &&"head".equals(bone.getName())&&PostGrabEffects.highlight())
            light=net.minecraft.client.renderer.LightTexture.pack(10,8);
        boolean pushed = contact.push(poses, bone);
        try {
            super.renderRecursively(poses, mob, bone, type, buffers, vertices, reRender, partial, light, overlay, colour);
        } finally {
            if (pushed) poses.popPose();
        }
    }

    private void renderBody(ListeningEntity entity,float yaw,float partialTick,PoseStack poses,MultiBufferSource buffers,int light){
        float modelScale=entity.v10Model()?1.0f:0.70f;
        withScale(modelScale);
        if(entity.transforming()){
            float seconds=Math.min(5.2f,(entity.morphAge()+partialTick)/20f);
            shadowRadius=seconds<3.78f?0.55f:0.25f;
            if(seconds<3.78f)super.render(entity,yaw,partialTick,poses,buffers,light);
            if(seconds>=3.42f)morphPlayer.render(entity,yaw,partialTick,seconds,poses,buffers,light);
            return;
        }
        // Preserve the full silhouette scale; the texture erodes into smoke.
        float visible=entity.repelling()?PursuerPresentation.visibleScale(entity.presentationRepelAge()+partialTick):1.0f;
        withScale(modelScale*(entity.repelling()?entity.getScale():1.0f));
        shadowRadius=0.55f*visible*(entity.repelling()?entity.getScale():1.0f);
        super.render(entity,yaw,partialTick,poses,buffers,light);
        if(entity.repelling())PursuerAudio.recoil(net.minecraft.client.Minecraft.getInstance(),entity,true);
    }
}

