package wasthatyou.darkness.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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
    private EncounterClient(){}
    public static void initialize(){
        EntityRendererRegistry.register(EncounterEntities.LISTENER,ListenerRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(EncounterPayload.TYPE,(payload,ctx)->{
            var mc=Minecraft.getInstance();
            if(mc.level==null)return;
            if(payload.kind()==0){clear();return;}
            if(world!=mc.level||current==null||current.id()!=payload.id()){
                clear();world=mc.level;current=payload;
                BlackoutLighting.set(world.getLightEngine(),payload.region());dirty(payload.region());
            }else current=payload;
            timeout=45;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->clear());
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(current==null)return;
            if(mc.level!=world||mc.player==null||--timeout<=0){clear();return;}
            var p=mc.player.blockPosition();
            boolean now=current.region().contains(p.getX(),p.getY(),p.getZ());
            if(now&&!inside&&DarknessClient.terrorSoundsEnabled()){
                SoundEvent cue=SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("was-that-you",current.kind()==2?"darkness.dead_silence_start":"darkness.blackout_start"));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(cue,0.75f,0.58f));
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
        current=null;world=null;timeout=0;inside=false;
    }
    static boolean silence(){return inside&&current!=null&&current.kind()==EncounterRules.DEAD_SILENCE;}
    private static final class ListenerRenderer extends HumanoidMobRenderer<ListeningEntity,HumanoidModel<ListeningEntity>>{
        private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("was-that-you","textures/entity/listener.png");
        ListenerRenderer(EntityRendererProvider.Context ctx){super(ctx,new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)),0.4f);}
        @Override public ResourceLocation getTextureLocation(ListeningEntity entity){return TEXTURE;}
    }
}
