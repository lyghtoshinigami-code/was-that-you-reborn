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
    private final PursuerMorphOther morphOther;
    private ListeningEntity discoveryRenderEntity;
    private org.joml.Matrix4f discoveryCameraToWorld;
    PursuerRenderer(EntityRendererProvider.Context context){
        super(context,new PursuerModel());
        morphPlayer=new PursuerMorphPlayer(context);
        morphOther=new PursuerMorphOther(context);
        addRenderLayer(new PursuerEyesLayer(this));
        withScale(0.70f);
        shadowRadius=0.55f;
    }
    @Override public void render(ListeningEntity entity,float yaw,float partialTick,PoseStack poses,MultiBufferSource buffers,int light){
        withScale(0.70f);
        if(entity.transforming()&&entity.v9Preview()){
            float seconds=Math.min(8.5f,(entity.morphAge()+partialTick)/20f);
            shadowRadius=seconds<6.4f?0.55f*Math.max(0.15f,1f-Math.max(0,seconds-5.15f)/1.25f):0.25f;
            if(seconds<6.4f)super.render(entity,yaw,partialTick,poses,buffers,light);
            if(seconds>=5.9f)morphOther.render(entity,partialTick,seconds,poses,buffers,light);
            return;
        }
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
        if(entity.testingLight()){
            discoveryRenderEntity=entity;
            discoveryCameraToWorld=new org.joml.Matrix4f(poses.last().pose()).invert();
        }
        try{super.render(entity,yaw,partialTick,poses,buffers,light);}
        finally{discoveryRenderEntity=null;discoveryCameraToWorld=null;}
        if(entity.repelling())PursuerAudio.recoil(net.minecraft.client.Minecraft.getInstance(),entity,true);
    }
    @Override public void renderCubesOfBone(PoseStack pose,software.bernie.geckolib.cache.object.GeoBone bone,
            com.mojang.blaze3d.vertex.VertexConsumer buffer,int light,int overlay,int color){
        var entity=discoveryRenderEntity;
        if(entity!=null&&discoveryCameraToWorld!=null){
            String name=bone.getName();
            if(name.contains("hand")||name.contains("digit")||name.contains("forearm")||name.contains("upper_arm")){
                var point=new org.joml.Vector3f();
                pose.last().pose().transformPosition(point);
                discoveryCameraToWorld.transformPosition(point);
                var pos=net.minecraft.core.BlockPos.containing(entity.getX()+point.x,entity.getY()+point.y,entity.getZ()+point.z);
                int local=entity.level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK,pos);
                light=net.minecraft.client.renderer.LightTexture.pack(local,net.minecraft.client.renderer.LightTexture.sky(light));
            }
        }
        super.renderCubesOfBone(pose,bone,buffer,light,overlay,color);
    }
}

