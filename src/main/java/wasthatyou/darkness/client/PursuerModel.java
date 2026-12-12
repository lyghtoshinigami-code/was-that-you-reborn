package wasthatyou.darkness.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.animation.AnimationState;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerHuntRules;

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
        if(entity.v9Preview()&&!entity.repelling()&&!entity.transforming()&&!entity.comparisonPreview()){
            if(entity.attackPoseTicks()>0){applyV9Strike(entity,state.getPartialTick());return;}
            if(entity.targeting()){
                var head=getAnimationProcessor().getBone("head");
                if(head!=null){head.setRotZ(head.getRotZ()+0.18f);head.setRotX(head.getRotX()-0.12f);}
            }
        }
        if(!entity.targeting()||!entity.visualConfirmed()||entity.repelling()||entity.transforming())return;
        var processor=getAnimationProcessor();
        var head=processor.getBone("head");
        if(head!=null){
            float t=Mth.clamp((entity.targetAge()+state.getPartialTick())/(entity.v9Preview()?5f:13f),0f,1f);
            // GeckoLib's model yaw is opposite the world-space relative yaw.
            head.setRotY(PursuerHuntRules.modelYaw(Mth.wrapDegrees(entity.targetYaw()),t));
        }
    }
    // Rig-specific additive strike, no incompatible legacy animation tracks.
    private void applyV9Strike(ListeningEntity entity,float partial){
        float age=16-entity.attackPoseTicks()+partial;
        float pull=Mth.clamp(age/3f,0,1)*(1-Mth.clamp((age-3)/3f,0,1));
        float strike=Mth.clamp((age-3)/3f,0,1)*(1-Mth.clamp((age-6)/10f,0,1));
        rotate("body",-0.14f*pull+0.28f*strike,0,0);
        rotate("chest",0.18f*strike,-0.22f*strike,0);
        rotate("right_upper_arm",0.45f*pull-1.12f*strike,0.18f*pull,-0.28f*strike);
        rotate("right_forearm",0.30f*pull-0.55f*strike,0,0.15f*strike);
        rotate("left_upper_arm",-0.28f*strike,0,0.12f*strike);
        rotate("head",-0.17f*strike,0,0);
        rotate("jaw",0.36f*strike,0,0);
    }
    private void rotate(String name,float x,float y,float z){
        var bone=getAnimationProcessor().getBone(name);
        if(bone!=null){bone.setRotX(bone.getRotX()+x);bone.setRotY(bone.getRotY()+y);bone.setRotZ(bone.getRotZ()+z);}
    }
}
