package wasthatyou.darkness.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.animation.AnimationState;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerHuntRules;

/** V5.1 target_acquired keeps its authored head motion. Freeze other animated bones
 * in the original target clip's initial pose rather than allowing a torso/limb turn. */
final class PursuerModel extends DefaultedEntityGeoModel<ListeningEntity>{
    // Bedrock rotation degrees from target_acquired's first keyframe.
    private static final String[] FIXED={"body","chest","neck","jaw","left_upper_arm","left_forearm","left_hand",
        "left_digit_0","left_digit_1","left_digit_2","left_shackle_1","left_shackle_2","left_shackle_3","left_shackle_4",
        "right_upper_arm","right_forearm","right_hand","right_digit_0","right_digit_1","right_digit_2","right_shackle_1",
        "right_shackle_2","right_shackle_3","left_thigh","left_shin","left_foot","right_thigh","right_shin","right_foot",
        "hip_chain_1","hip_chain_2","hip_chain_3"};
    private static final float[][] ROT={
        {0,0,0},{3,0,0},{0,3,0},{2,0,0},
        {-2.9959f,0.1569f,2.9959f},{-6,0,1},{2,0,0},{-3.4f,0,0},{-4,0,0},{-4.6f,0,0},
        {5.9855f,0.4178f,-3.9782f},{0,0,0},{0,0,0},{0,0,0},
        {-2.9959f,-0.1569f,-2.9959f},{-5,0,-1},{2,0,0},{-3.4f,0,0},{-4,0,0},{-4.6f,0,0},
        {4.9879f,-0.3483f,3.9848f},{0,0,0},{0,0,0},
        {-2.7143f,-0.8272f,-1.3447f},{6.6694f,-1.1256f,2.3806f},{-3.958f,1.7591f,-1.2111f},
        {-2.7143f,0.8272f,1.3447f},{6.6694f,1.1256f,-2.3806f},{-3.958f,-1.7591f,1.2111f},
        {0,0,0},{0,0,0},{0,0,0}
    };
    private static final float RAD=(float)(Math.PI/180.0);
    PursuerModel(){super(ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer"));}
    @Override public ResourceLocation getTextureResource(ListeningEntity entity){
        ResourceLocation base=super.getTextureResource(entity);
        if(!entity.repelling())return base;
        return PursuerDissolveTextures.texture(base,entity.repulsionAge());
    }
    @Override public void setCustomAnimations(ListeningEntity entity,long instanceId,AnimationState<ListeningEntity> state){
        super.setCustomAnimations(entity,instanceId,state);
        if(!entity.targeting()||!entity.visualConfirmed()||entity.repelling()||entity.transforming())return;
        var processor=getAnimationProcessor();
        for(int i=0;i<FIXED.length;i++){
            var bone=processor.getBone(FIXED[i]);
            if(bone==null)continue;
            bone.setRotX(-ROT[i][0]*RAD);bone.setRotY(-ROT[i][1]*RAD);bone.setRotZ(ROT[i][2]*RAD);
            bone.setPosX(0);bone.setPosY(i==0?-0.55f:0);bone.setPosZ(0);
        }
        var head=processor.getBone("head");
        if(head!=null){
            float t=Mth.clamp((entity.targetAge()+state.getPartialTick())/13f,0f,1f);
            // GeckoLib's model yaw is opposite the world-space relative yaw.
            head.setRotY(PursuerHuntRules.modelYaw(Mth.wrapDegrees(entity.targetYaw()),t));
        }
    }
}
