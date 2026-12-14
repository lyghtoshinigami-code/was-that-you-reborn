package wasthatyou.darkness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import wasthatyou.darkness.events.ListeningEntity;

/** Cinematic preview: the same zombie-layer silhouette and texture as OtherPresenceRenderer. */
final class PursuerMorphOther {
    private final HumanoidModel<ListeningEntity> model;
    PursuerMorphOther(EntityRendererProvider.Context context){
        model=new HumanoidModel<>(context.bakeLayer(ModelLayers.ZOMBIE));
    }
    private static final float[] TIMES={5.9f,6.08f,6.24f,6.4f,6.75f,7.08f,7.18f,7.28f,7.65f,8.05f,8.2f,8.5f};
    private static float sample(float t,float... values){
        for(int i=1;i<TIMES.length;i++)if(t<=TIMES[i]){
            float a=Mth.clamp((t-TIMES[i-1])/(TIMES[i]-TIMES[i-1]),0f,1f);
            a=a*a*(3f-2f*a);
            return Mth.lerp(a,values[i-1],values[i]);
        }
        return values[values.length-1];
    }
    private static void rotate(ModelPart part,float x,float y,float z){
        part.xRot=x*Mth.DEG_TO_RAD;part.yRot=y*Mth.DEG_TO_RAD;part.zRot=z*Mth.DEG_TO_RAD;
    }
    void render(ListeningEntity mob,float partialTick,float t,PoseStack poses,MultiBufferSource buffers,int light){
        model.setAllVisible(true);model.attackTime=0;model.riding=false;model.young=false;model.crouching=false;
        model.setupAnim(mob,0,0,0,0,0);
        float lean=sample(t,34,32,27,19,13,6,15,5,2,0,0,0);
        rotate(model.body,lean,0,sample(t,-8,-6,7,-4,3,0,7,-3,0,0,0,0));
        rotate(model.head,sample(t,40,35,20,15,8,-4,15,-2,0,0,0,0),
                sample(t,-25,-20,-15,-11,-7,-5,-8,-5,-4,-4,0,0),
                sample(t,28,25,17,-12,7,-5,18,-9,-3,-3,0,0));
        rotate(model.leftArm,sample(t,-64,-52,-35,-23,-9,-4,-18,-3,0,0,0,0),0,
                sample(t,-35,-25,-20,-12,-7,-4,-14,-3,0,0,0,0));
        rotate(model.rightArm,sample(t,-12,-19,-35,-45,-22,-8,-4,-12,0,0,0,0),0,
                sample(t,24,21,13,11,8,4,2,9,0,0,0,0));
        rotate(model.leftLeg,sample(t,-13,-10,-9,-6,-3,0,0,0,0,0,0,0),0,0);
        rotate(model.rightLeg,sample(t,10,8,6,4,2,0,0,0,0,0,0,0),0,0);
        model.hat.copyFrom(model.head);
        float sx=sample(t,.16,.32,.61,.89,1.02,1,1,1,1,1,1,1);
        float sy=sample(t,.35,.51,.74,.91,1.02,1,1,1,1,1,1,1);
        poses.pushPose();
        try{
            poses.mulPose(Axis.YP.rotationDegrees(180f-Mth.rotLerp(partialTick,mob.yBodyRotO,mob.yBodyRot)));
            poses.scale(-sx,-sy,sx);poses.translate(0,-1.501f,0);
            model.renderToBuffer(poses,buffers.getBuffer(RenderType.entityCutoutNoCull(OtherPresenceRenderer.TEXTURE)),light,OverlayTexture.NO_OVERLAY,-1);
        }finally{poses.popPose();}
    }
}
