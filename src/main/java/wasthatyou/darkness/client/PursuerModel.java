package wasthatyou.darkness.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import software.bernie.geckolib.cache.object.GeoBone;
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
    /** The exported skull faces -Z. Convert world-relative aim to the local
     * frame of the animated neck, preserving authored head roll. */
    private static void aimV10Head(GeoBone head,float worldYaw,float worldPitch,float weight){
        double yaw=Math.toRadians(-worldYaw),pitch=Math.toRadians(-worldPitch);
        Vector3d direction=new Vector3d(-Math.sin(yaw)*Math.cos(pitch),Math.sin(pitch),-Math.cos(yaw)*Math.cos(pitch));
        Quaterniond parent=new Quaterniond();
        for(GeoBone bone=head.getParent();bone!=null;bone=bone.getParent()){
            parent=new Quaterniond().rotateZYX(bone.getRotZ(),bone.getRotY(),bone.getRotX()).mul(parent);
        }
        parent.invert().transform(direction);
        new Quaterniond().rotateZ(-head.getRotZ()).transform(direction);
        float localYaw=(float)Math.atan2(-direction.x,-direction.z);
        float localPitch=(float)Math.atan2(direction.y,Math.hypot(direction.x,direction.z));
        float maxYaw=(float)Math.toRadians(75),maxPitch=(float)Math.toRadians(65);
        head.setRotY(Mth.lerp(weight,head.getRotY(),Mth.clamp(localYaw,-maxYaw,maxYaw)));
        head.setRotX(Mth.lerp(weight,head.getRotX(),Mth.clamp(localPitch,-maxPitch,maxPitch)));
    }
    @Override public void setCustomAnimations(ListeningEntity entity,long instanceId,AnimationState<ListeningEntity> state){
        super.setCustomAnimations(entity,instanceId,state);
        if(entity.v10Model()){
            if(entity.grabScene()!=0)return;
            PursuerJawAudio.sample(entity,instanceId,getAnimationResource(entity),state.getPartialTick());
            // The world movement already advances a real airborne/drop body. Keep the
            // authored limb rotations, but do not add the preview's root travel twice.
            var current=state.getController().getCurrentAnimation();
            if(!entity.comparisonPreview()&&entity.physicalAnimation()>0&&current!=null
                    &&("animation.pursuer."+wasthatyou.darkness.events.PursuerAnimationCatalog.name(entity.physicalAnimation())).equals(current.animation().name())){
                var root=getAnimationProcessor().getBone("root");
                if(root!=null){root.setPosX(0);root.setPosY(0);root.setPosZ(0);}
                return;
            }
            if(entity.acousticOnly()||entity.repelling()||entity.transforming()||entity.comparisonPreview()
                    ||entity.traversalPose()||entity.attackPoseTicks()>0||entity.silenceIntro()||entity.lightRoaring()||entity.lightFleeing())return;
            // The V10 run asset has no root yaw track. Do not carry yaw from a previous turn clip.
            if(current!=null&&"animation.pursuer.run".equals(current.animation().name())&&!entity.targeting()&&entity.uprightStage()==0){
                var root=getAnimationProcessor().getBone("root");
                if(root!=null)root.setRotY(0);
            }
            var head=getAnimationProcessor().getBone("head");
            if(head!=null){
                float weight=entity.gazeWeight();
                if(weight>0.001f)aimV10Head(head,entity.gazeYaw(),entity.gazePitch(),weight);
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
