package wasthatyou.darkness.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import wasthatyou.darkness.events.*;

public final class EncounterClient {
    private static EncounterPayload current;
    private static ClientLevel world;
    private static int timeout;
    private static boolean inside;
    private static int announcedId=-1;
    private static volatile BlackoutRegion renderRegion;
    private EncounterClient(){}
    public static void initialize(){
        KeyMapping permission=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.was-that-you.hearing_permissions",GLFW.GLFW_KEY_F9,"category.was-that-you"));
        ClientPlayNetworking.registerGlobalReceiver(HearingConsentPayload.State.TYPE,(p,ctx)->{
            if(ctx.client().screen instanceof HearingConsentScreen screen)screen.receive(p.allowed());
        });
        EntityRendererRegistry.register(EncounterEntities.LISTENER,ListenerRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(EncounterPayload.TYPE,(payload,ctx)->{
            var mc=Minecraft.getInstance();
            if(mc.level==null)return;
            if(payload.kind()==0){
                if(inside&&DarknessClient.terrorSoundsEnabled())mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("minecraft","block.amethyst_block.chime")),0.7f,0.22f));
                clear();return;
            }
            if(world!=mc.level||current==null||current.id()!=payload.id()){
                clear();world=mc.level;current=payload;
                renderRegion=payload.region();BlackoutLighting.set(world.getLightEngine(),payload.region());dirty(payload.region());
            }else current=payload;
            timeout=45;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->{clear();announcedId=-1;});
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            while(permission.consumeClick())if(mc.player!=null&&mc.screen==null&&ClientPlayNetworking.canSend(HearingConsentPayload.Request.TYPE)){
                mc.setScreen(new HearingConsentScreen());ClientPlayNetworking.send(new HearingConsentPayload.Request(0));
            }
            if(current==null)return;
            if(mc.level!=world||mc.player==null||--timeout<=0){clear();return;}
            var p=mc.player.blockPosition();
            boolean now=current.region().contains(p.getX(),p.getY(),p.getZ());
            if(now&&announcedId!=current.id()){
                announcedId=current.id();
                if(DarknessClient.terrorSoundsEnabled()){
                SoundEvent cue=SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("was-that-you",current.kind()==2?"darkness.dead_silence_start":"darkness.blackout_start"));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(cue,0.75f,0.58f));
                }
            }
            inside=now;
        });
    }
    private static void dirty(BlackoutRegion r){
        var renderer=Minecraft.getInstance().levelRenderer;
        for(int x=Math.floorDiv(r.x()-r.radius()-1,16);x<=Math.floorDiv(r.x()+r.radius()+1,16);x++)
            for(int y=Math.floorDiv(r.y()-r.halfHeight()-1,16);y<=Math.floorDiv(r.y()+r.halfHeight()+1,16);y++)
                for(int z=Math.floorDiv(r.z()-r.radius()-1,16);z<=Math.floorDiv(r.z()+r.radius()+1,16);z++)renderer.setSectionDirty(x,y,z);
    }
    private static void clear(){
        if(world!=null&&current!=null){BlackoutLighting.set(world.getLightEngine(),null);if(Minecraft.getInstance().level==world)dirty(current.region());}
        current=null;world=null;renderRegion=null;timeout=0;inside=false;
    }
    public static boolean masksDynamicLight(net.minecraft.core.BlockPos pos){var r=renderRegion;return r!=null&&r.contains(pos.getX(),pos.getY(),pos.getZ());}
    static boolean silence(){return inside&&current!=null&&current.kind()==EncounterRules.DEAD_SILENCE;}
    private static final class ListenerModel extends HumanoidModel<ListeningEntity>{
        ListenerModel(net.minecraft.client.model.geom.ModelPart root){super(root);}
        @Override public void setupAnim(ListeningEntity e,float swing,float amount,float age,float yaw,float pitch){
            super.setupAnim(e,swing,amount,age,yaw,pitch);
            if(e.investigating()&&amount<0.08f){head.zRot=0.18f*(float)Math.sin(age*0.12);head.xRot+=0.12f;}
            else head.zRot=0;
            if(e.isSprinting()){rightArm.xRot*=1.20f;leftArm.xRot*=1.20f;}
        }
    }
    private static final class ListenerRenderer extends HumanoidMobRenderer<ListeningEntity,ListenerModel>{
        private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("was-that-you","textures/entity/listener.png");
        ListenerRenderer(EntityRendererProvider.Context ctx){super(ctx,new ListenerModel(ctx.bakeLayer(ModelLayers.ZOMBIE)),0.4f);}
        @Override public ResourceLocation getTextureLocation(ListeningEntity entity){return TEXTURE;}
    }
}
