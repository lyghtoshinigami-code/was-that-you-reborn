package wasthatyou.darkness.client;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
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
        PresencePlayerModel(net.minecraft.client.model.geom.ModelPart root){super(root,false);}
        private int animatedId=-1;
        private float lastAge,travelPhase,travelAmount;
        @Override public void setupAnim(OtherPresenceEntity mob,float limbSwing,float limbSwingAmount,float age,float yaw,float pitch){
            crouching=mob.isShiftKeyDown();
            super.setupAnim(mob,limbSwing,limbSwingAmount,age,yaw,pitch);
            // Client movement interpolation is authoritative for gait; do not
            // depend solely on MobRenderer's potentially weak limbSwingAmount.
            if(animatedId!=mob.getId()){animatedId=mob.getId();lastAge=age;travelPhase=0;travelAmount=0;}
            float dt=Mth.clamp(age-lastAge,0f,2f);lastAge=age;
            double dx=mob.getX()-mob.xo,dz=mob.getZ()-mob.zo;
            float speed=(float)Math.sqrt(dx*dx+dz*dz);
            float target=Mth.clamp(Math.max(limbSwingAmount*1.8f,speed*5.0f),0f,1f);
            travelAmount=Mth.lerp(Mth.clamp(dt*.45f,0f,1f),travelAmount,target);
            travelPhase+=dt*(.18f+Math.max(speed,limbSwingAmount*.2f)*3.1f);
            if(!mob.isInWater()&&!mob.isPassenger()&&!mob.isFallFlying()){
                float a=Mth.cos(travelPhase)*1.35f*travelAmount;
                rightLeg.xRot=a;leftLeg.xRot=-a;
                boolean rightUsing=mob.isUsingItem()&&mob.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND;
                boolean leftUsing=mob.isUsingItem()&&mob.getUsedItemHand()==net.minecraft.world.InteractionHand.OFF_HAND;
                if(!rightUsing&&attackTime<=.001f)rightArm.xRot=-a;
                if(!leftUsing)leftArm.xRot=a;
                rightPants.copyFrom(rightLeg);leftPants.copyFrom(leftLeg);
                rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
            }
        }
    }
    @Override public ResourceLocation getTextureLocation(OtherPresenceEntity mob){return TEXTURE;}
}
