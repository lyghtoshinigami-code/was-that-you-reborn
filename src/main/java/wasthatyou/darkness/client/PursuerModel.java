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
        return entity.v10Preview()?resource("geo/entity/pursuer_v10.geo.json"):entity.v9Preview()?resource("geo/entity/pursuer_v9.geo.json"):super.getModelResource(entity);
    }
    @Override public ResourceLocation getAnimationResource(ListeningEntity entity){
        return entity.v10Preview()?resource("animations/entity/pursuer_v10.animation.json"):entity.v9Preview()?resource("animations/entity/pursuer_v9.animation.json"):super.getAnimationResource(entity);
    }
    @Override public ResourceLocation getTextureResource(ListeningEntity entity){
        ResourceLocation base=entity.v10Preview()?resource("textures/entity/pursuer_v10.png"):entity.v9Preview()?resource("textures/entity/pursuer_v9.png"):super.getTextureResource(entity);
        if(!entity.repelling())return base;
        return PursuerDissolveTextures.texture(base,entity.presentationRepelAge());
    }
    @Override public void setCustomAnimations(ListeningEntity entity,long instanceId,AnimationState<ListeningEntity> state){
        super.setCustomAnimations(entity,instanceId,state);
        if(entity.v10Preview()){
            if(entity.v10Manifesting())for(String name:ManifestationEffects.BONES){
                var bone=getAnimationProcessor().getBone(name);if(bone!=null)bone.setTrackingMatrices(true);
            }
            return; // Preserve authored transforms.
        }
        if(entity.v9Preview()&&!entity.acousticOnly()&&!entity.repelling()&&!entity.transforming()&&!entity.comparisonPreview()){
            if(entity.attackPoseTicks()>0)return; // Authored attack_swipe owns the full rig.
            if(entity.restingPose()){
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
