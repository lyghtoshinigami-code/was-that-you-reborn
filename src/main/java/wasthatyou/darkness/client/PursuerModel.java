package wasthatyou.darkness.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.animation.AnimationState;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerHuntRules;
import wasthatyou.darkness.events.PursuerPresentation;

/** Preserve authored V5.1 bone tracks; only steer the visual target head. */
final class PursuerModel extends DefaultedEntityGeoModel<ListeningEntity>{
    PursuerModel(){super(ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer"));}
    private static ResourceLocation resource(String path){return ResourceLocation.fromNamespaceAndPath("was-that-you",path);}
    @Override public ResourceLocation getModelResource(ListeningEntity entity){
        return entity.v9Preview()?resource("geo/entity/pursuer_v9.geo.json"):super.getModelResource(entity);
    }
    @Override public ResourceLocation getAnimationResource(ListeningEntity entity){
        return entity.v9Preview()?resource("animations/entity/pursuer_v9.animation.json"):super.getAnimationResource(entity);
    }
    @Override public ResourceLocation getTextureResource(ListeningEntity entity){
        ResourceLocation base=entity.v9Preview()?resource("textures/entity/pursuer_v9.png"):super.getTextureResource(entity);
        if(!entity.repelling())return base;
        return PursuerDissolveTextures.texture(base,entity.presentationRepelAge());
    }
    @Override public void setCustomAnimations(ListeningEntity entity,long instanceId,AnimationState<ListeningEntity> state){
        super.setCustomAnimations(entity,instanceId,state);
        if(entity.v10Model()){
            if(entity.acousticOnly()||entity.repelling()||entity.transforming()||entity.comparisonPreview()
                    ||entity.attackPoseTicks()>0||entity.silenceIntro()||entity.lightRoaring()||entity.lightFleeing())return;
            var head=getAnimationProcessor().getBone("head");
            if(head!=null){
                float weight=entity.gazeWeight();
                float yaw=(float)Math.toRadians(-entity.gazeYaw());
                float pitch=(float)Math.toRadians(entity.gazePitch());
                // Preserve authored roll and blend only the local look axes.
                head.setRotY(Mth.lerp(weight,head.getRotY(),yaw));
                head.setRotX(Mth.lerp(weight,head.getRotX(),pitch));
            }
            return;
        }
        if(entity.v9Preview()&&!entity.repelling()&&!entity.transforming()&&!entity.comparisonPreview()){
            if(entity.attackPoseTicks()>0)return; // Authored attack_swipe owns the full rig.
            if(entity.restingPose()&&!entity.v10Model()){
                var head=getAnimationProcessor().getBone("head");
                if(head!=null){
                    float tilt=PursuerPresentation.restingTilt(entity.tickCount,state.getPartialTick(),entity.investigating());
                    head.setRotZ(head.getRotZ()+tilt);
                    if(entity.investigating())head.setRotX(head.getRotX()-0.12f);
                }
            }else if(entity.targeting()){
                var head=getAnimationProcessor().getBone("head");
                if(head!=null){head.setRotZ(head.getRotZ()+0.18f);head.setRotX(head.getRotX()-0.12f);}
            }
        }
        if(!entity.targeting()||(!entity.v9Preview()&&!entity.visualConfirmed())||entity.repelling()||entity.transforming())return;
        var processor=getAnimationProcessor();
        var head=processor.getBone("head");
        if(head!=null){
            float t=Mth.clamp((entity.targetAge()+state.getPartialTick())/(entity.v9Preview()?(entity.visualConfirmed()?5f:4f):13f),0f,1f);
            // GeckoLib's model yaw is opposite the world-space relative yaw.
            head.setRotY(PursuerHuntRules.modelYaw(Mth.wrapDegrees(entity.targetYaw()),t));
        }
    }
}
