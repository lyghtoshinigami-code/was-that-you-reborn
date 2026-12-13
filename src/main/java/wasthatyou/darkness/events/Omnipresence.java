package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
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
        int lastKind=-1;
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
        if(n.anchor==null||n.anchor.distanceToSqr(p.position())>14*14){
            // Abstract anchor is relocated, never a physical body or navigation target.
            double angle=level.random.nextDouble()*Math.PI*2;
            double r=6+level.random.nextDouble()*6;
            n.anchor=p.position().add(Math.cos(angle)*r,0,Math.sin(angle)*r);
        }
        boolean occupied=!ManifestationController.free()||BlackoutEvents.eventActive();
        if(physical||occupied){
            n.physical=true;
            n.nextPulse=Math.max(n.nextPulse,now+160);
            n.nextAttempt=Math.max(n.nextAttempt,now+240);
            return false;
        }
        if(n.physical){n.physical=false;n.nextPulse=now+100+level.random.nextInt(121);n.nextAttempt=now+240+level.random.nextInt(161);}
        if(now<pauseUntil)return false;
        // Night patrol is independent of the light and exposure timer. A single
        // physical identity still owns the slot; retry only once per second.
        if(exposure<wasthatyou.darkness.DarknessRules.FATAL_TICKS&&NocturnalPresenceRules.night(level.getDayTime())&&now>=n.nextNightAttempt){
            n.nextNightAttempt=now+NocturnalPresenceRules.RETRY_TICKS;
            if(PursuerManifestations.spawnNight(p)){
                n.physical=true;
                return false; // Ambient patrol never takes ownership of exposure.
            }
        }
        // Daytime retains the authored exposure escalation.
        if(exposure>0||light==0)return false;
        if(now>=n.nextPulse){
            n.nextPulse=now+(light<=7?120:360)+level.random.nextInt(light<=7?161:361);
            // Far less frequent in bright areas; use a subtle existing fictional sound.
            if(level.hasChunkAt(BlockPos.containing(n.anchor))&&ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE)){
                int kind=(n.lastKind+1+level.random.nextInt(3))%4;n.lastKind=kind;
                float gain=light<=7?0.24f:0.10f;
                ServerPlayNetworking.send(p,new PresencePulsePayload(n.anchor.x,n.anchor.y+0.9,n.anchor.z,kind,gain));
                // Pick a new nearby angle for the next cue, with a coherent stationary origin between cues.
                n.anchor=null;
            }
        }
        if(now<n.nextAttempt)return false;
        n.nextAttempt=now+240+level.random.nextInt(161);
        // A dim environment may offer a body without forcing the player into True Darkness.
        // The normal spawn routine still validates darkness, room, route, and single ownership.
        return !NocturnalPresenceRules.night(level.getDayTime())&&light<=Math.min(7,PursuerAdaptation.repelThreshold()-1)&&PursuerManifestations.spawn(p,!surface);
    }
    public static String status(ServerPlayer p){
        var n=states.get(p.getUUID());
        if(PursuerManifestations.ambient(p))return "NIGHT STALKER";
        if(!ManifestationController.free()||BlackoutEvents.eventActive())return "PHYSICAL / OCCUPIED";
        return n==null?"INACTIVE":"ABSTRACT";
    }
}
