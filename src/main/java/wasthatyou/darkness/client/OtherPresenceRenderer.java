package wasthatyou.darkness.client;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.platform.NativeImage;
import wasthatyou.darkness.events.OtherPresenceEntity;

/** Provisional charcoal silhouette; no player skin or Pursuer art. */
final class OtherPresenceRenderer extends MobRenderer<OtherPresenceEntity,HumanoidModel<OtherPresenceEntity>>{
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("was-that-you","other_presence_runtime");
    OtherPresenceRenderer(EntityRendererProvider.Context context){
        super(context,new PresencePlayerModel(context.bakeLayer(ModelLayers.PLAYER)),0.25f);
        addLayer(new net.minecraft.client.renderer.entity.layers.ItemInHandLayer<>(this,context.getItemInHandRenderer()));
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
            new HumanoidModel<OtherPresenceEntity>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new HumanoidModel<OtherPresenceEntity>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
        var img=new NativeImage(64,64,false);
        for(int y=0;y<64;y++)for(int x=0;x<64;x++){
            int v=24+Math.floorMod(x*13+y*17+x*y*3,11);
            img.setPixelRGBA(x,y,0xff000000|((v+2)<<16)|(v<<8)|v);
        }
        for(int y=8;y<16;y++)for(int x=8;x<16;x++){
            int v=(y==11&&(x==9||x==14))?14:36+Math.floorMod(x*3+y*5,7);
            img.setPixelRGBA(x,y,0xff000000|((v+2)<<16)|(v<<8)|v);
        }
        Minecraft.getInstance().getTextureManager().register(TEXTURE,new DynamicTexture(img));
    }
    private static final class PresencePlayerModel extends PlayerModel<OtherPresenceEntity>{
        private final java.util.Map<OtherPresenceEntity,HeadPose> poses=new java.util.WeakHashMap<>();
        private static final class HeadPose{float yaw,pitch,age;HeadPose(float y,float p,float a){yaw=y;pitch=p;age=a;}}
        PresencePlayerModel(net.minecraft.client.model.geom.ModelPart root){super(root,false);}
        @Override public void setupAnim(OtherPresenceEntity mob,float limbSwing,float limbSwingAmount,float age,float yaw,float pitch){
            crouching=mob.isShiftKeyDown();
            // LivingEntityRenderer supplies the interpolated vanilla attackTime.
            // Do not synthesize a second swing or modify the player's arm geometry.
            super.setupAnim(mob,limbSwing,limbSwingAmount,age,yaw,pitch);
            // Render-only damped gaze. Never feed this pose back into aiming,
            // block interaction, raycasts, or the movement engine.
            if(!mob.externalPresentation()){poses.remove(mob);head.zRot=0;hat.copyFrom(head);return;}
            float partial=age-(float)Math.floor(age);
            float bodyYaw=net.minecraft.util.Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
            float desired=bodyYaw+yaw;
            // Short, irregular-looking peripheral glances while walking only.
            // The synced safe-travel flag excludes work, ledges and jumps.
            float glance=0;
            if(mob.externalRelaxed()&&limbSwingAmount>.08f){
                float cycle=(age+Math.floorMod(mob.getId()*17,103))%103f;
                if(cycle>=62&&cycle<=83){
                    float t=(cycle-62)/21f;
                    glance=(float)(Math.sin(Math.PI*t)*12*(Math.floorMod((int)((age+Math.floorMod(mob.getId()*17,103))/103),2)==0?1:-1));
                }
            }
            desired+=glance;
            var pose=poses.get(mob);
            if(pose==null||age<pose.age||age-pose.age>8){pose=new HeadPose(desired,pitch,age);poses.put(mob,pose);}
            float dt=Math.max(0,Math.min(2,age-pose.age));
            float blend=(float)(1-Math.exp(-.38*dt));
            float dy=net.minecraft.util.Mth.wrapDegrees(desired-pose.yaw);
            pose.yaw+=net.minecraft.util.Mth.clamp(dy*blend,-22*dt,22*dt);
            pose.pitch+=net.minecraft.util.Mth.clamp((pitch-pose.pitch)*blend,-15*dt,15*dt);
            pose.age=age;
            float relative=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(pose.yaw-bodyYaw),-65,65);
            float still=1-net.minecraft.util.Mth.clamp(limbSwingAmount*3,0,1);
            float phase=age*.075f+mob.getId()*.31f;
            head.yRot=(float)Math.toRadians(relative);
            head.xRot=(float)Math.toRadians(net.minecraft.util.Mth.clamp(pose.pitch,-85,85));
            head.zRot=(float)Math.toRadians(still*(1.4*Math.sin(phase)+.7*Math.sin(phase*.37))+(mob.externalRelaxed()?1.1*Math.sin(limbSwing*.6662):0));
            hat.copyFrom(head);
        }
    }
    // Local render suppression closes the gap between a mouse turn and the server's removal packet.
    private final java.util.Set<OtherPresenceEntity> perceived=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    @Override public boolean shouldRender(OtherPresenceEntity mob,net.minecraft.client.renderer.culling.Frustum frustum,double x,double y,double z){
        if(mob.peripheralScene()){
            if(perceived.contains(mob))return false;
            var player=Minecraft.getInstance().player;
            if(player!=null){
                var delta=mob.getEyePosition().subtract(player.getEyePosition());
                if(delta.lengthSqr()<64*64&&wasthatyou.darkness.events.PresenceRules.manifestationDirect(delta.normalize().dot(player.getLookAngle()))
                        &&player.hasLineOfSight(mob)){
                    perceived.add(mob);return false;
                }
            }
        }
        return super.shouldRender(mob,frustum,x,y,z);
    }
    @Override public ResourceLocation getTextureLocation(OtherPresenceEntity mob){return TEXTURE;}
}
