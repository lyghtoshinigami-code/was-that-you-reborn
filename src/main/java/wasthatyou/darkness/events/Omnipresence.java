package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.List;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Blocks;
import wasthatyou.darkness.OmnipresenceSoundscape;
import wasthatyou.darkness.OmnipresenceSoundscape.Cue;
import wasthatyou.darkness.OmnipresenceSoundscape.Context;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import wasthatyou.darkness.PresencePulsePayload;

/** One abstract identity with local per-player encounter context, not a second entity.
 * Position follows only within the game; no chunks are loaded and nothing is persisted externally. */
public final class Omnipresence {
    private static final class Nearby {
        Vec3 anchor;
        long nextPulse,nextAttempt,nextNightAttempt;
        boolean physical;
        Cue lastCue;
        List<Cue> scene=List.of();
        int cueIndex;
        double direction;
        void cancelScene(){scene=List.of();cueIndex=0;anchor=null;}
    }
    private static final Map<UUID,Nearby> states=new HashMap<>();
    private static long pauseUntil;
    private Omnipresence(){}
    static void pauseForPreview(MinecraftServer server){
        pauseUntil=server.overworld().getGameTime()+200;
    }
    public static void clear(){states.clear();pauseUntil=0;}
    public static void retain(MinecraftServer server){
        Set<UUID> online=new HashSet<>();
        for(var p:server.getPlayerList().getPlayers())online.add(p.getUUID());
        states.keySet().retainAll(online);
    }
    public static void reset(ServerPlayer p){states.remove(p.getUUID());}
    /** Update every eligible tick. Existing True Darkness/surface thresholds take priority.
     * Returns true only for a new hunt that takes over the exposure timer. */
    public static boolean tick(ServerPlayer p,int light,int exposure,boolean surface,boolean physical){
        var level=p.serverLevel();long now=level.getGameTime();
        Nearby n=states.computeIfAbsent(p.getUUID(),id->{
            var state=new Nearby();state.nextPulse=now+160+level.random.nextInt(201);
            state.nextAttempt=now+240+level.random.nextInt(161);return state;
        });
        boolean occupied=!ManifestationController.free()||BlackoutEvents.eventActive();
        if(physical||occupied){
            n.physical=true;n.cancelScene();
            n.nextPulse=Math.max(n.nextPulse,now+160);
            n.nextAttempt=Math.max(n.nextAttempt,now+240);
            return false;
        }
        if(n.physical){n.physical=false;n.nextPulse=now+100+level.random.nextInt(121);n.nextAttempt=now+240+level.random.nextInt(161);}
        if(now<pauseUntil){n.cancelScene();n.nextPulse=Math.max(n.nextPulse,pauseUntil+100);return false;}
        // Night patrol is independent of the light and exposure timer. A single
        // physical identity still owns the slot; retry only once per second.
        if(exposure<wasthatyou.darkness.DarknessRules.FATAL_TICKS&&NocturnalPresenceRules.night(level.getDayTime())&&now>=n.nextNightAttempt){
            n.nextNightAttempt=now+NocturnalPresenceRules.RETRY_TICKS;
            if(PursuerManifestations.spawnNight(p)){
                n.physical=true;n.cancelScene();
                return false; // Ambient patrol never takes ownership of exposure.
            }
        }
        // Daytime retains the authored exposure escalation.
        if(exposure>0||light==0){
            if(!n.scene.isEmpty()){n.cancelScene();n.nextPulse=now+OmnipresenceSoundscape.delay(light<=7,level.random::nextInt);}
            return false;
        }
        if(now>=n.nextPulse)playPulse(p,n,now,light,surface);
        if(now<n.nextAttempt)return false;
        n.nextAttempt=now+240+level.random.nextInt(161);
        // A dim environment may offer a body without forcing the player into True Darkness.
        // The normal spawn routine still validates darkness, room, route, and single ownership.
        return !NocturnalPresenceRules.night(level.getDayTime())&&light<=Math.min(7,PursuerAdaptation.repelThreshold()-1)&&PursuerManifestations.spawn(p,!surface);
    }
    /** Called only when a new scene starts, never scans beyond loaded nearby blocks. */
    private static Context context(ServerPlayer p,boolean surface){
        var level=p.serverLevel();var pos=p.blockPosition();
        boolean covered=!level.canSeeSky(pos.above());
        if(covered||!surface){
            int built=0;
            for(int dx=-4;dx<=4;dx+=2)for(int dz=-4;dz<=4;dz+=2)
                for(int dy:new int[]{-1,0,2,3}){
                    var sample=pos.offset(dx,dy,dz);
                    if(!level.hasChunkAt(sample))continue;
                    var block=level.getBlockState(sample);
                    if(block.is(BlockTags.DOORS))return Context.HOUSE;
                    if((block.is(BlockTags.PLANKS)||block.is(Blocks.STONE_BRICKS)||block.is(Blocks.GLASS)||block.is(Blocks.GLASS_PANE))&&++built>=3)return Context.HOUSE;
                }
            if(!surface)return Context.CAVE;
        }
        var biome=level.getBiome(pos);
        if(biome.is(BiomeTags.IS_FOREST)||biome.is(BiomeTags.IS_TAIGA)||biome.is(BiomeTags.IS_JUNGLE))return Context.FOREST;
        for(int dx=-4;dx<=4;dx+=4)for(int dz=-4;dz<=4;dz+=4){
            var sample=pos.offset(dx,2,dz);
            if(level.hasChunkAt(sample)&&(level.getBlockState(sample).is(BlockTags.LEAVES)||level.getBlockState(sample).is(BlockTags.LOGS)))return Context.FOREST;
        }
        return Context.OPEN;
    }
    /** Select the surface from the actual nearby sound origin, with a contextual fallback. */
    private static Cue stepAt(ServerPlayer p,Vec3 origin,Context context){
        var level=p.serverLevel();var pos=BlockPos.containing(origin);
        if(!level.hasChunkAt(pos))return OmnipresenceSoundscape.defaultStep(context);
        var block=level.getBlockState(pos.below());
        if(block.is(BlockTags.PLANKS)||block.is(BlockTags.LOGS))return Cue.WOOD_STEP;
        if(block.is(BlockTags.SAND))return Cue.SAND_STEP;
        if(block.is(Blocks.GRAVEL))return Cue.GRAVEL_STEP;
        if(block.is(Blocks.SNOW)||block.is(Blocks.SNOW_BLOCK)||block.is(Blocks.POWDER_SNOW)||level.getBlockState(pos).is(Blocks.SNOW))return Cue.SNOW_STEP;
        if(block.is(BlockTags.DIRT)||block.is(Blocks.GRASS_BLOCK)||block.is(BlockTags.LEAVES))return Cue.GRASS_STEP;
        if(block.is(Blocks.STONE)||block.is(Blocks.DEEPSLATE)||block.is(Blocks.COBBLESTONE)||block.is(Blocks.STONE_BRICKS))return Cue.HUMAN_STEP;
        return OmnipresenceSoundscape.defaultStep(context);
    }
    private static void playPulse(ServerPlayer p,Nearby n,long now,int light,boolean surface){
        var level=p.serverLevel();boolean dim=light<=7;
        if(n.scene.isEmpty()){
            Context ctx=context(p,surface);
            n.cueIndex=0;
            double angle=level.random.nextDouble()*Math.PI*2;
            double radius=6+level.random.nextDouble()*5;
            n.anchor=p.position().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius);
            n.direction=angle+(level.random.nextBoolean()?1:-1)*Math.PI/2;
            n.scene=OmnipresenceSoundscape.plan(ctx,n.lastCue,stepAt(p,n.anchor,ctx),level.random::nextInt);
        }
        // Never move a half-finished scene to a different location if the player runs away.
        if(n.anchor==null||n.anchor.distanceToSqr(p.position())>14*14||
                !level.hasChunkAt(BlockPos.containing(n.anchor))||!ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE)){
            n.cancelScene();n.nextPulse=now+OmnipresenceSoundscape.delay(dim,level.random::nextInt);return;
        }
        Cue cue=n.scene.get(n.cueIndex++);
        float gain=(dim?.29f:.18f)*(.85f+level.random.nextFloat()*.15f);
        if(cue.animal())gain*=.90f;
        if(cue==Cue.WHISPER||cue==Cue.LOW)gain*=.72f;
        ServerPlayNetworking.send(p,new PresencePulsePayload(n.anchor.x,n.anchor.y+(cue.footstep()?.1:.9),n.anchor.z,cue.ordinal(),gain));
        n.lastCue=cue;
        if(n.cueIndex>=n.scene.size()){
            n.cancelScene();n.nextPulse=now+OmnipresenceSoundscape.delay(dim,level.random::nextInt);
        }else{
            // One plausible direction, not three unrelated points around the listener.
            boolean walking=cue.footstep()&&n.scene.get(n.cueIndex).footstep();
            double distance=walking?.55+level.random.nextDouble()*.45:1.3+level.random.nextDouble()*1.2;
            if(cue==Cue.KNOCK||cue==Cue.TOOL||cue==Cue.DIG)distance*=.25;
            n.anchor=n.anchor.add(Math.cos(n.direction)*distance,0,Math.sin(n.direction)*distance);
            n.nextPulse=now+(walking?OmnipresenceSoundscape.stepGap(level.random::nextInt):OmnipresenceSoundscape.sequenceGap(level.random::nextInt));
        }
    }
    public static String status(ServerPlayer p){
        var n=states.get(p.getUUID());
        if(PursuerManifestations.ambient(p))return "NIGHT STALKER";
        if(!ManifestationController.free()||BlackoutEvents.eventActive())return "PHYSICAL / OCCUPIED";
        return (n==null?"INACTIVE":"ABSTRACT")+(NocturnalPresenceRules.night(p.serverLevel().getDayTime())?" | NIGHT: "+PursuerManifestations.nightStatus(p):"");
    }
}
