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
        private int animatedId=-1,lastBlockSwing;
        private float miningStart=-100;
        @Override public void setupAnim(OtherPresenceEntity mob,float limbSwing,float limbSwingAmount,float age,float yaw,float pitch){
            if(animatedId!=mob.getId()){animatedId=mob.getId();lastBlockSwing=0;miningStart=-100;}
            int pulse=mob.blockSwingAnimation();
            if(pulse!=0&&pulse!=lastBlockSwing){miningStart=age;}
            lastBlockSwing=pulse;
            float progress=(age-miningStart)/6f;
            boolean mining=progress>=0&&progress<1&&!mob.isUsingItem();
            // Restore the exact vanilla player walk/run cycle. Suppress the
            // generic attack pose only during the explicit block-swing pulse.
            float vanillaAttack=attackTime;
            if(mining)attackTime=0;
            crouching=mob.isShiftKeyDown();
            super.setupAnim(mob,limbSwing,limbSwingAmount,age,yaw,pitch);
            attackTime=vanillaAttack;
            if(mining){
                float arc=Mth.sin(progress*(float)Math.PI);
                var arm=mob.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT?rightArm:leftArm;
                float side=mob.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT?1f:-1f;
                // First-person-like repeated strike in third person; the
                // actual equipped item follows the model part automatically.
                arm.xRot=Mth.lerp(arc,arm.xRot,-1.65f+head.xRot*.35f);
                arm.yRot-=side*.18f*arc;
                arm.zRot+=side*.10f*arc;
                rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
            }
        }
    }
    @Override public ResourceLocation getTextureLocation(OtherPresenceEntity mob){return TEXTURE;}
}
