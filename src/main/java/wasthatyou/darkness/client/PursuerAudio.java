package wasthatyou.darkness.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerPresentation;

/** Positional presentation only: never feeds the server's hearing or changes AI. */
final class PursuerAudio {
    private enum Mood { IDLE, LISTEN, INVESTIGATE, STALK, WALK, RUN, STAND_UP,
        STAND_IDLE, STAND_DOWN, ROAR, REPEL, DISCOVERY, RETREAT, ATTACK, MORPH }
    private static final class Track {
        Vec3 position;
        Mood mood;
        int age, stepTicks, nextStep, nextVoice;
        boolean alternate, v4, custom;
        SimpleSoundInstance voice;
        Track(Vec3 position){this.position=position;}
    }
    private static final Map<UUID,Track> tracks=new HashMap<>();
    private static final HashSet<UUID> recoilPlayed=new HashSet<>();
    private static ClientLevel world;
    private PursuerAudio(){}
    static void reset(){
        var manager=Minecraft.getInstance().getSoundManager();
        for(var track:tracks.values())if(track.voice!=null)manager.stop(track.voice);
        tracks.clear();recoilPlayed.clear();world=null;
    }
    private static void ensureWorld(Minecraft mc){if(mc.level!=world){reset();world=mc.level;}}
    private static boolean has(Minecraft mc,String ns,String marker){
        return mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(ns,marker)).isPresent();
    }
    private static Mood mood(ListeningEntity mob){
        if(mob.transforming())return Mood.MORPH;
        if(mob.repelling())return Mood.REPEL;
        if(mob.testingLight())return Mood.DISCOVERY;
        if(mob.lightRoaring()||mob.silenceIntro())return Mood.ROAR;
        if(mob.lightFleeing())return Mood.RETREAT;
        if(mob.uprightStage()>0)return switch(mob.uprightStage()){
            case 1->Mood.STAND_UP;case 2->Mood.STAND_IDLE;default->Mood.STAND_DOWN;};
        if(mob.attackPoseTicks()>0)return Mood.ATTACK;
        if(mob.runningAnimation())return Mood.RUN;
        if(mob.targeting())return Mood.LISTEN;
        if(mob.investigating())return Mood.INVESTIGATE;
        if(mob.stalking())return Mood.STALK;
        if(mob.acousticOnly()&&mob.restingPose())return Mood.LISTEN;
        return mob.restingPose()?Mood.IDLE:Mood.WALK;
    }
    static void recoil(Minecraft mc,ListeningEntity mob,boolean rendering){
        ensureWorld(mc);
        if(mc.player==null||!DarknessClient.terrorSoundsEnabled()||!mob.repelling()||!mob.localRepelSound()||mob.distanceToSqr(mc.player)>32*32)return;
        if(!PursuerPresentation.recoilAudioDue(mob.repulsionAge(),rendering)||!recoilPlayed.add(mob.getUUID()))return;
        // Preserve renderer/tick deduplication and the authored recoil bank as fallback.
        var id=has(mc,"wty_pursuer_audio","overhaul.marker")?ResourceLocation.fromNamespaceAndPath("wty_pursuer_audio","pursuer.repel"):
            has(mc,"wty_darkness_audio","v4.marker")?ResourceLocation.fromNamespaceAndPath("wty_darkness_audio","darkness.repel"):
            ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.repel");
        emit(mc,mob,id,0.96f,1.0f);
    }
    static void tick(Minecraft mc){
        ensureWorld(mc);
        if(mc.level==null||mc.player==null||!DarknessClient.terrorSoundsEnabled()){
            for(var t:tracks.values())stopVoice(mc,t);
            tracks.clear();return;
        }
        var seen=new HashSet<UUID>();var present=new HashSet<UUID>();
        for(var entity:mc.level.entitiesForRendering()){
            if(!(entity instanceof ListeningEntity mob)||!mob.isAlive()||mob.comparisonPreview())continue;
            UUID id=mob.getUUID();present.add(id);
            if(mob.distanceToSqr(mc.player)>32*32)continue;
            seen.add(id);
            Track t=tracks.computeIfAbsent(id,key->new Track(mob.position()));
            if(t.age==0||t.age%100==0){
                t.v4=has(mc,"wty_darkness_audio","v4.marker");
                t.custom=has(mc,"wty_pursuer_audio","overhaul.marker");
            }
            Mood next=mood(mob);
            double motion=mob.position().subtract(t.position).horizontalDistance();
            t.position=mob.position();
            if(t.mood!=next){
                stopVoice(mc,t);
                t.mood=next;t.age=0;t.nextVoice=0;
                enter(mc,mob,t);
            }else t.age++;
            if(next==Mood.REPEL){recoil(mc,mob,false);continue;}
            if(next==Mood.MORPH||next==Mood.ROAR||next==Mood.DISCOVERY||next==Mood.STAND_UP||next==Mood.STAND_DOWN||next==Mood.STAND_IDLE||next==Mood.LISTEN||next==Mood.ATTACK){
                t.stepTicks=0;
                if(next==Mood.DISCOVERY&&t.age==44)voice(mc,mob,t,"discovery",0.34f,0.84f);
                continue;
            }
            if(motion>=0.008&&motion<=1.5&&mob.onGround()){
                if(t.nextStep==0)t.nextStep=stepInterval(mob,t);
                if(++t.stepTicks>=t.nextStep){
                    playStep(mc,mob,t);
                    t.stepTicks=0;t.alternate=!t.alternate;t.nextStep=stepInterval(mob,t);
                }
            }else{t.stepTicks=0;t.nextStep=0;}
            if(t.age>=t.nextVoice)ambient(mc,mob,t);
        }
        tracks.entrySet().removeIf(e->{if(seen.contains(e.getKey()))return false;stopVoice(mc,e.getValue());return true;});
        recoilPlayed.retainAll(present);
    }
    private static void stopVoice(Minecraft mc,Track t){if(t.voice!=null){mc.getSoundManager().stop(t.voice);t.voice=null;}}
    private static void enter(Minecraft mc,ListeningEntity mob,Track t){
        switch(t.mood){
            case ROAR -> voice(mc,mob,t,"roar",mob.silenceIntro()?1.0f:0.90f,0.92f);
            case DISCOVERY -> voice(mc,mob,t,"curiosity",0.30f,0.88f);
            case STAND_UP -> {cue(mc,mob,t,"stand",0.58f,0.79f);voice(mc,mob,t,"breath",0.44f,0.70f);}
            case STAND_DOWN -> cue(mc,mob,t,"stand",0.30f,0.88f);
            case ATTACK -> voice(mc,mob,t,"attack",0.72f,1.08f);
            case INVESTIGATE -> {if(mob.acousticOnly())cue(mc,mob,t,"scrape",0.31f,0.79f);t.nextVoice=18;}
            case RETREAT -> {voice(mc,mob,t,"retreat",0.34f,1.05f);t.nextVoice=45;}
            case RUN -> t.nextVoice=12;
            case STALK -> t.nextVoice=80+mc.level.random.nextInt(80);
            default -> t.nextVoice=45+mc.level.random.nextInt(60);
        }
    }
    private static void ambient(Minecraft mc,ListeningEntity mob,Track t){
        var r=mc.level.random;
        switch(t.mood){
            case RUN -> {voice(mc,mob,t,"pant",0.46f,1.12f);t.nextVoice=t.age+24+r.nextInt(20);}
            case INVESTIGATE -> {
                if(r.nextBoolean())voice(mc,mob,t,"investigate",0.37f,0.84f);
                else cue(mc,mob,t,mob.acousticOnly()?"scrape":"curiosity",0.25f,0.90f);
                t.nextVoice=t.age+42+r.nextInt(45);
            }
            case STALK -> {if(r.nextInt(3)==0)voice(mc,mob,t,"breath",0.16f,0.78f);t.nextVoice=t.age+85+r.nextInt(100);}
            case RETREAT -> {if(r.nextBoolean())voice(mc,mob,t,"retreat",0.25f,1.10f);t.nextVoice=t.age+45+r.nextInt(45);}
            case IDLE,WALK -> {
                if(r.nextInt(4)!=0)voice(mc,mob,t,r.nextInt(5)==0?"curiosity":"breath",0.33f,0.83f);
                t.nextVoice=t.age+50+r.nextInt(85);
            }
            default -> t.nextVoice=t.age+80;
        }
    }
    private static int stepInterval(ListeningEntity mob,Track t){
        int base=mob.v9Preview()?(mob.runningAnimation()?9:mob.stalking()?14:11):PursuerPresentation.stepInterval(mob.runningAnimation());
        return Math.max(5,base+(t.alternate?1:-1));
    }
    private static void playStep(Minecraft mc,ListeningEntity mob,Track t){
        boolean run=mob.runningAnimation(),quiet=mob.stalking();
        float gain=run?0.72f:quiet?0.20f:0.56f;
        float pitch=(run?1.02f:0.76f)+(t.alternate?0.05f:-0.03f);
        cue(mc,mob,t,"step",gain,pitch);
        var block=mc.level.getBlockState(mob.blockPosition().below());
        if(!block.isAir())emit(mc,mob,block.getSoundType().getStepSound().getLocation(),gain*0.35f,pitch);
        if(!quiet||mc.level.random.nextInt(3)==0)cue(mc,mob,t,"chain",gain*(run?0.36f:0.24f),run?1.1f:0.77f);
        if(mob.acousticOnly()&&!run&&mc.level.random.nextInt(3)==0)cue(mc,mob,t,"scrape",0.23f,0.82f);
    }
    private static ResourceLocation event(Track t,String name){
        if(t.custom)return ResourceLocation.fromNamespaceAndPath("wty_pursuer_audio","pursuer."+name);
        boolean v4=t.v4&&switch(name){case "breath","pant","investigate","retreat","roar","attack","step"->true;default->false;};
        return ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer."+(v4?"v4.":"fallback.")+name);
    }
    private static void voice(Minecraft mc,ListeningEntity mob,Track t,String name,float gain,float pitch){
        stopVoice(mc,t);
        t.voice=cue(mc,mob,t,name,gain,pitch);
    }
    private static SimpleSoundInstance cue(Minecraft mc,ListeningEntity mob,Track t,String name,float gain,float pitch){
        return emit(mc,mob,event(t,name),gain,pitch+(mc.level.random.nextFloat()-0.5f)*0.10f);
    }
    private static SimpleSoundInstance emit(Minecraft mc,ListeningEntity mob,ResourceLocation id,float gain,float pitch){
        var sound=new SimpleSoundInstance(id,SoundSource.MASTER,gain,pitch,RandomSource.create(),false,0,
            SoundInstance.Attenuation.LINEAR,mob.getX(),mob.getY(),mob.getZ(),false);
        mc.getSoundManager().play(sound);return sound;
    }
}
