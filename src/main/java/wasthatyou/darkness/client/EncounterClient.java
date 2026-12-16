package wasthatyou.darkness.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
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
    private static int warningTicks,noiseTimeout,gameNoise,voiceNoise;
    private static boolean voiceEnabled;
    private static volatile BlackoutRegion renderRegion;
    private EncounterClient(){}
    public static void initialize(){
        PursuerDissolveTextures.initialize();
        ManifestationEffects.initialize();
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g,delta)->renderNoise(g));
        ClientPlayNetworking.registerGlobalReceiver(NoiseMeterPayload.TYPE,(p,ctx)->{
            ctx.client().execute(()->{
                if(current==null||current.kind()!=EncounterRules.DEAD_SILENCE||current.id()!=p.encounterId())return;
                gameNoise=Math.max(0,Math.min(100,p.game()));voiceNoise=Math.max(0,Math.min(100,p.voice()));
                voiceEnabled=p.voiceEnabled();noiseTimeout=10;
            });
        });
        KeyMapping permission=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.was-that-you.hearing_permissions",GLFW.GLFW_KEY_F9,"category.was-that-you"));
        ClientPlayNetworking.registerGlobalReceiver(HearingConsentPayload.State.TYPE,(p,ctx)->{
            if(ctx.client().screen instanceof HearingConsentScreen screen)screen.receive(p.allowed());
        });
        EntityRendererRegistry.register(EncounterEntities.LISTENER,PursuerRenderer::new);
        EntityRendererRegistry.register(EncounterEntities.OTHER,OtherPresenceRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(EncounterPayload.TYPE,(payload,ctx)->{
            var mc=Minecraft.getInstance();
            if(mc.level==null)return;
            if(payload.kind()==0){
                if(current==null||current.id()!=payload.id())return;
                if(inside&&DarknessClient.terrorSoundsEnabled())mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("minecraft","block.amethyst_block.chime")),0.7f,0.22f));
                clear();return;
            }
            if(world!=mc.level||current==null||current.id()!=payload.id()){
                clear();world=mc.level;current=payload;
                renderRegion=payload.region();BlackoutLighting.set(world.getLightEngine(),payload.region());dirty(payload.region());
            }else current=payload;
            timeout=45;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->{clear();PursuerAudio.reset();announcedId=-1;});
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            PursuerAudio.tick(mc);
            if(warningTicks>0)warningTicks--;
            if(noiseTimeout>0&&--noiseTimeout==0){gameNoise=voiceNoise=0;voiceEnabled=false;}
            while(permission.consumeClick())if(mc.player!=null&&mc.screen==null&&ClientPlayNetworking.canSend(HearingConsentPayload.Request.TYPE)){
                if(ClientPlayNetworking.canSend(wasthatyou.voice.ConsentPackets.Request.TYPE))
                    ClientPlayNetworking.send(new wasthatyou.voice.ConsentPackets.Request(wasthatyou.voice.ConsentPackets.OPEN,false));
            }
            if(current==null)return;
            if(mc.level!=world||mc.player==null||--timeout<=0){clear();return;}
            var p=mc.player.blockPosition();
            boolean now=current.region().contains(p.getX(),p.getY(),p.getZ());
            if(now&&announcedId!=current.id()){
                announcedId=current.id();
                if(current.kind()==EncounterRules.DEAD_SILENCE)warningTicks=100;
                if(DarknessClient.terrorSoundsEnabled()&&current.kind()!=EncounterRules.DEAD_SILENCE){
                SoundEvent cue=SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.blackout_start"));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(cue,0.75f,0.58f));
                }
            }
            inside=now;
            if(silence()&&DarknessClient.lightingStrength()>0&&mc.level.random.nextInt(2)==0){
                // Local smoke haze, bounded particle count; the dense fog is handled by the renderer.
                for(int i=0;i<3;i++){
                    double x=mc.player.getX()+(mc.level.random.nextDouble()-0.5)*18,z=mc.player.getZ()+(mc.level.random.nextDouble()-0.5)*18,y=mc.player.getY()+mc.level.random.nextDouble()*3.2;
                    var q=net.minecraft.core.BlockPos.containing(x,y,z);
                    if(mc.level.hasChunkAt(q)&&mc.level.getBlockState(q).getCollisionShape(mc.level,q).isEmpty())
                        mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,x,y,z,0,0.015,0);
                }
            }
            if(!inside){gameNoise=voiceNoise=0;voiceEnabled=false;noiseTimeout=0;}
        });
    }
    private static void renderNoise(net.minecraft.client.gui.GuiGraphics g){
        var mc=Minecraft.getInstance();
        if(!silence()||mc.player==null||mc.screen!=null||mc.options.hideGui)return;
        var font=mc.font;
        int height=Math.min(88,Math.max(32,g.guiHeight()/3)),width=7;
        int x=g.guiWidth()-15,y=(g.guiHeight()-height)/2;
        int peak=Math.max(gameNoise,voiceNoise);
        // Single vertical volume meter; bottom to top, no numbers or separate channel labels.
        g.fill(x-2,y-2,x+width+2,y+height+2,0xa0101013);
        int filled=(int)Math.ceil(height*peak/100.0);
        for(int i=0;i<height;i+=4){
            int bottom=y+height-i,top=Math.max(y,bottom-3);
            boolean active=i<filled;
            int color=i>=height*0.75?0xffca514a:i>=height*0.35?0xffc5a26c:0xffa7bcb5;
            g.fill(x,top,x+width,bottom,active?color:0xff35353b);
        }
        if(warningTicks>0){
            g.drawCenteredString(font,net.minecraft.network.chat.Component.translatable("hud.was-that-you.silence.title"),g.guiWidth()/2,24,0xffe4d8ce);
            g.drawCenteredString(font,net.minecraft.network.chat.Component.translatable("hud.was-that-you.silence.warning"),g.guiWidth()/2,38,0xffe4d8ce);
        }
    }
    private static void dirty(BlackoutRegion r){
        var renderer=Minecraft.getInstance().levelRenderer;
        for(int x=Math.floorDiv(r.x()-r.radius()-1,16);x<=Math.floorDiv(r.x()+r.radius()+1,16);x++)
            for(int y=Math.floorDiv(r.y()-r.halfHeight()-1,16);y<=Math.floorDiv(r.y()+r.halfHeight()+1,16);y++)
                for(int z=Math.floorDiv(r.z()-r.radius()-1,16);z<=Math.floorDiv(r.z()+r.radius()+1,16);z++)renderer.setSectionDirty(x,y,z);
    }
    private static void clear(){
        if(world!=null&&current!=null){BlackoutLighting.set(world.getLightEngine(),null);if(Minecraft.getInstance().level==world)dirty(current.region());}
        current=null;world=null;renderRegion=null;timeout=0;inside=false;warningTicks=noiseTimeout=gameNoise=voiceNoise=0;voiceEnabled=false;
    }
    public static boolean masksDynamicLight(net.minecraft.core.BlockPos pos){var r=renderRegion;return r!=null&&r.contains(pos.getX(),pos.getY(),pos.getZ());}
    public static int visualEncounter(net.minecraft.core.BlockPos pos){
        return current!=null&&masksDynamicLight(pos)?current.kind():0;
    }
    static boolean silence(){return inside&&current!=null&&current.kind()==EncounterRules.DEAD_SILENCE;}
}
