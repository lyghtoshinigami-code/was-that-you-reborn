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

/** Physical footfalls: the same V4 asset bank, at the moving creature, not at the player. */
final class PursuerAudio {
    private record Step(Vec3 position,int movingTicks,boolean running){}
    private static final Map<UUID,Step> steps=new HashMap<>();
    private static UUID recoilPlayed;
    private static boolean warnedMissingStoneStep,playedStoneStep;
    private static final HashSet<UUID> roaring=new HashSet<>();
    private static ClientLevel world;
    private PursuerAudio(){}
    static void reset(){steps.clear();PursuerJawAudio.reset();recoilPlayed=null;roaring.clear();world=null;warnedMissingStoneStep=false;playedStoneStep=false;}
    private static void ensureWorld(Minecraft mc){if(mc.level!=world){reset();world=mc.level;}}
    static void recoil(Minecraft mc,ListeningEntity mob,boolean rendering){
        ensureWorld(mc);
        if(mc.player==null||!DarknessClient.terrorSoundsEnabled()||!mob.repelling()||!mob.localRepelSound()||mob.distanceToSqr(mc.player)>32*32)return;
        if(!PursuerPresentation.recoilAudioDue(mob.repulsionAge(),rendering)||mob.getUUID().equals(recoilPlayed))return;
        recoilPlayed=mob.getUUID();
        var id=ResourceLocation.fromNamespaceAndPath("wty_darkness_audio","darkness.repel");
        // One sound per manifestation. A delayed tracking packet must not silently lose it.
        emit(mc,mob,id,0.96f,1.0f);
        System.out.println("[WTY LIGHT REPEL] audio start age="+mob.repulsionAge()+" render="+rendering);
    }
    static void tick(Minecraft mc){
        ensureWorld(mc);
        if(mc.level==null||mc.player==null||!DarknessClient.terrorSoundsEnabled()){steps.clear();return;}
        var seen=new HashSet<UUID>();var roarSeen=new HashSet<UUID>();
        for(var entity:mc.level.entitiesForRendering()){
            if(!(entity instanceof ListeningEntity mob)||!mob.isAlive()||mob.distanceToSqr(mc.player)>32*32)continue;
            if(mob.repelling()){
                recoil(mc,mob,false);
                continue;
            }
            if(mob.lightRoaring()||mob.silenceIntro()){
                roarSeen.add(mob.getUUID());
                if(roaring.add(mob.getUUID()))emit(mc,mob,ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.boundary_roar"),mob.silenceIntro()?1.0f:0.9f,1.0f);
                continue;
            }
            if(mob.targeting()||mob.transforming())continue;
            UUID id=mob.getUUID();seen.add(id);
            var old=steps.get(id);Vec3 pos=mob.position();
            boolean running=mob.runningAnimation();
            double motion=old==null?0:pos.subtract(old.position()).horizontalDistance();
            if(old==null||motion<0.008||motion>1.5||!mob.onGround()){
                steps.put(id,new Step(pos,0,running));continue;
            }
            int ticks=old.movingTicks()+1;
            if(old.running()!=running)ticks=Math.min(ticks,PursuerPresentation.stepInterval(running));
            int interval=mob.v9Preview()?(running?9:mob.stalking()?14:11):PursuerPresentation.stepInterval(running);
            if(ticks>=interval){
                play(mc,mob,running);
                ticks=0;
            }
            steps.put(id,new Step(pos,ticks,running));
        }
        steps.keySet().retainAll(seen);roaring.retainAll(roarSeen);
    }
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> STONE_SURFACES =
        net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer_stone_surfaces"));
    private static boolean stoneSurface(net.minecraft.world.level.block.state.BlockState state){
        if(state.is(STONE_SURFACES))return true;
        var type=state.getSoundType();
        if(type==net.minecraft.world.level.block.SoundType.STONE)return true;
        // Match the acoustic material, including modded blocks using these vanilla sound events.
        var event=type.getStepSound().getLocation();
        if(!event.getNamespace().equals("minecraft"))return false;
        return switch(event.getPath()){
            case "block.stone.step", "block.deepslate.step", "block.deepslate_bricks.step",
                 "block.deepslate_tiles.step", "block.polished_deepslate.step", "block.tuff.step",
                 "block.tuff_bricks.step", "block.polished_tuff.step", "block.calcite.step",
                 "block.basalt.step", "block.netherrack.step", "block.nether_bricks.step",
                 "block.dripstone_block.step", "block.pointed_dripstone.step", "block.blackstone.step" -> true;
            default -> false;
        };
    }
    private static void play(Minecraft mc,ListeningEntity mob,boolean running){
        var foot=net.minecraft.core.BlockPos.containing(mob.getX(),mob.getY()-0.15,mob.getZ());
        var surface=mc.level.getBlockState(foot);
        if(surface.isAir())surface=mc.level.getBlockState(mob.getOnPos());
        if(stoneSurface(surface)){
            if(mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("was-that-you",
                    "sounds/darkness/pursuer/v10/pursuer_stone_step_v4_01.ogg")).isEmpty()){
                if(!warnedMissingStoneStep){
                    warnedMissingStoneStep=true;
                    System.err.println("[WTY PURSUER AUDIO] Missing V4 stone footstep bank; verify the packaged resources. Legacy stone steps disabled.");
                }
                return;
            }
            if(!playedStoneStep){
                playedStoneStep=true;
                System.out.println("[WTY PURSUER AUDIO] V10 V4 stone footstep bank active (four variants)");
            }
            float gain=running?0.82f:mob.stalking()?0.36f:0.72f;
            emit(mc,mob,ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer.v10.stone_step"),gain,1.0f);
            return;
        }
        String ns=mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("wty_darkness_audio","v4.marker")).isPresent()?"wty_darkness_audio":"was-that-you";
        float pitch=(running?1.01f:0.76f)+mc.level.random.nextFloat()*0.05f;
        float gain=running?0.69f:mob.stalking()?0.35f:0.62f;
        emit(mc,mob,ResourceLocation.fromNamespaceAndPath(ns,"darkness.scatter.heavy_step"),gain,pitch);
        emit(mc,mob,ResourceLocation.fromNamespaceAndPath("was-that-you","darkness.scatter.heavy_chain"),gain*0.16f,pitch*0.95f);
    }
    static void jawImpact(Minecraft mc,ListeningEntity mob){
        if(mc.player==null||!DarknessClient.terrorSoundsEnabled()||mob.distanceToSqr(mc.player)>32*32)return;
        // One non-looping positional sound. Minecraft picks exactly one of the four equally weighted samples.
        mc.getSoundManager().play(new SimpleSoundInstance(ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer.v10.jaw_impact"),
            SoundSource.MASTER,0.85f,1.0f,RandomSource.create(),false,0,
            SoundInstance.Attenuation.LINEAR,mob.getX(),mob.getEyeY(),mob.getZ(),false));
    }
    private static void emit(Minecraft mc,ListeningEntity mob,ResourceLocation id,float gain,float pitch){
        mc.getSoundManager().play(new SimpleSoundInstance(id,SoundSource.MASTER,gain,pitch,RandomSource.create(),false,0,
            SoundInstance.Attenuation.LINEAR,mob.getX(),mob.getY(),mob.getZ(),false));
    }
}
