package wasthatyou.darkness;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import wasthatyou.darkness.events.BlackoutEvents;
import wasthatyou.darkness.events.PursuerRepulsion;
import wasthatyou.darkness.events.PursuerManifestations;
import wasthatyou.darkness.events.PursuerAdaptation;
import net.minecraft.world.level.levelgen.Heightmap;

/** Server-authoritative exposure. No dependency on the speech runtime. */
public final class DarknessRuntime {
    private record State(DarknessDomain.State domain,boolean active) {}
    private static final Map<ServerPlayer, State> states = new IdentityHashMap<>();
    private static int tick;
    private static final java.util.Set<ServerPlayer> physicalLast=java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ServerPlayer,Integer> retryAt=new IdentityHashMap<>(),surfaceTicks=new IdentityHashMap<>();
    private record RepelOpportunity(int exposure,int expires){}
    private static final Map<ServerPlayer,RepelOpportunity> portableRepel=new IdentityHashMap<>();
    private static DarknessDomain.Balance balance=DarknessDomain.DEFAULT;
    private static final java.util.Random RANDOM=new java.util.Random();
    private static final String VERSION="ENCOUNTERS-1";
    private static State initial(){return new State(DarknessDomain.State.initial(balance),false);}
    private DarknessRuntime() {}
    public static int safeLightThreshold(){return balance.safeMin();}
    static int placementThreshold(ServerPlayer p){
        return p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!BlackoutEvents.suppresses(p)?PursuerAdaptation.repelThreshold():0;
    }

    public static void initialize() {
        wasthatyou.darkness.events.ManifestationController.initialize();
        BlackoutEvents.initialize();
        wasthatyou.darkness.events.OtherPresenceEvents.initialize();
        PursuerRepulsion.initialize();
        PayloadTypeRegistry.playS2C().register(DarknessIntroPayload.TYPE,DarknessIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DarknessPayload.TYPE, DarknessPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LightRepelledPayload.TYPE, LightRepelledPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(DarknessRuntime::update);
        ServerLifecycleEvents.SERVER_STARTED.register(server-> { balance=DarknessBalanceConfig.load(); PursuerAdaptation.loadOptions(); states.clear();physicalLast.clear();retryAt.clear();surfaceTicks.clear();portableRepel.clear();PursuerManifestations.clear();LightPlacement.clear();tick=0;
            System.out.println("[WTY DARKNESS] "+VERSION+" loaded: "+balance); });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { states.clear();physicalLast.clear();retryAt.clear();surfaceTicks.clear();portableRepel.clear();PursuerManifestations.clear();LightPlacement.clear(); tick = 0; });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("wtydark")
                .then(Commands.literal("status").requires(source -> source.hasPermission(2)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    State state = states.getOrDefault(p, initial());
                    var d=state.domain();
                    System.out.println("[WTY DARKNESS "+VERSION+"] active=" +
                        state.active + " exposure=" + d.exposure() + "/" + DarknessRules.FATAL_TICKS +
                        " light="+d.light()+" band="+switch(d.band()){
                            case DarknessDomain.DARK -> "DARK"; case DarknessDomain.CLOSE -> "CLOSE";
                            case DarknessDomain.PERIPHERAL -> "PERIPHERAL"; case DarknessDomain.DISTANT -> "DISTANT";
                            default -> "SAFE";
                        }+" tolerance="+d.tolerance()+
                        " presence="+d.partialPresence()+" cooldown="+d.cooldown()+
                        " stage=" + DarknessRules.stage(d.exposure()));
                    return 1;
                }))));
    }

    public static boolean presencePressure(ServerPlayer p){
        var s=states.get(p);
        return surfaceTicks.getOrDefault(p,0)>=100||s!=null&&s.domain().exposure()>=100;
    }
    private static void sendPhysical(ServerPlayer p,boolean active,int light,int tolerance){
        if(ServerPlayNetworking.canSend(p,DarknessPayload.TYPE))
            ServerPlayNetworking.send(p,new DarknessPayload(active,0,light,balance.band(light),tolerance,balance.safeMin(),false,true,false));
    }
    private static void update(MinecraftServer server) {
        tick++;
        var players = server.getPlayerList().getPlayers();
        states.keySet().retainAll(players);physicalLast.retainAll(players);retryAt.keySet().retainAll(players);surfaceTicks.keySet().retainAll(players);portableRepel.keySet().retainAll(players);
        PursuerManifestations.retain(server);LightPlacement.retain(players);
        for (ServerPlayer p : players) {
            var level = p.serverLevel();
            boolean active = level.dimension().equals(Level.OVERWORLD);
            BlockPos feet = p.blockPosition();
            BlockPos eyes = BlockPos.containing(p.getEyePosition());
            boolean eligible = active && p.isAlive() && !p.isCreative() &&
                    !p.isSpectator() && !p.isSleeping() &&
                    level.hasChunkAt(feet) && level.hasChunkAt(eyes);
            int block=0,solar=0;
            if(eligible){
                block=Math.max(FunctionalDynamicLight.blockLight(level,feet),FunctionalDynamicLight.blockLight(level,eyes));
                if(BlackoutEvents.suppresses(p))block=0;
                int sky=Math.max(level.getBrightness(LightLayer.SKY,feet),level.getBrightness(LightLayer.SKY,eyes));
                solar=DarknessRules.effectiveSky(sky,level.getDayTime());
            }
            State old=states.getOrDefault(p,initial());
            var previous=old.domain();
            boolean physical=eligible&&(PursuerManifestations.active(p)||BlackoutEvents.physicalFor(p)||BlackoutEvents.silence(p));
            if(physical){
                boolean first=physicalLast.add(p);retryAt.remove(p);surfaceTicks.remove(p);portableRepel.remove(p);LightPlacement.clear(p);
                states.put(p,initial());
                if(first||tick%5==0)sendPhysical(p,active,Math.max(block,solar),PursuerAdaptation.tolerance(level));
                continue;
            }
            if(physicalLast.remove(p)){
                // A completed physical encounter never releases a queued fatal tick.
                old=initial();previous=old.domain();states.put(p,old);retryAt.remove(p);
            }
            if(!eligible)LightPlacement.clear(p);
            // Surface is a quiet, consecutive 10-second trigger, never TRUE DARKNESS.
            int terrain=eligible?level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,feet.getX(),feet.getZ()):Integer.MAX_VALUE;
            boolean surface=eligible&&WhereLightEnds.surface(feet.getY(),terrain,level.getBrightness(LightLayer.SKY,feet));
            if(surface){
                portableRepel.remove(p);
                int exposure=WhereLightEnds.surfaceExposure(surfaceTicks.getOrDefault(p,0),Math.max(block,solar),BlackoutEvents.suppresses(p));
                surfaceTicks.put(p,exposure);
                if(exposure==0)retryAt.remove(p);
                if(exposure>=WhereLightEnds.SURFACE_TICKS&&tick>=retryAt.getOrDefault(p,0)){
                    retryAt.put(p,tick+WhereLightEnds.RETRY_TICKS);
                    if(PursuerManifestations.spawn(p,false)){
                        surfaceTicks.remove(p);retryAt.remove(p);physicalLast.add(p);
                        DarknessMilestones.introduce(p);
                        states.put(p,initial());
                        sendPhysical(p,active,Math.max(block,solar),PursuerAdaptation.tolerance(level));
                        continue;
                    }
                }
                states.put(p,new State(DarknessDomain.State.initial(balance),active));
                if(ServerPlayNetworking.canSend(p,DarknessPayload.TYPE)&&(tick%5==0||previous.exposure()>0||!old.active()))
                    ServerPlayNetworking.send(p,new DarknessPayload(active,0,Math.max(block,solar),DarknessDomain.SAFE,PursuerAdaptation.tolerance(level),balance.safeMin(),false,false,false));
                continue;
            }
            if(surfaceTicks.remove(p)!=null)retryAt.remove(p);
            // Only a verified new light placement in the final ten seconds activates LIGHT REPEL.
            boolean mayRepel=eligible&&!BlackoutEvents.suppresses(p)&&solar<balance.safeMin();
            int placedLight=eligible?Math.max(level.getBrightness(LightLayer.BLOCK,feet),level.getBrightness(LightLayer.BLOCK,eyes)):0;
            int repelLight=DarknessRules.CAVE_REPEL_LIGHT;
            if(mayRepel&&previous.exposure()>=300)
                wasthatyou.darkness.events.ManifestationController.requestHumanoidExit();
            if(!mayRepel)portableRepel.remove(p);
            else if(DarknessRules.lateExposure(previous.exposure())&&!previous.resolved()
                    &&previous.band()!=DarknessDomain.SAFE&&block>=repelLight&&placedLight<repelLight
                    &&!portableRepel.containsKey(p)){
                // Selecting a torch before placing it must not erase the authored rescue.
                portableRepel.put(p,new RepelOpportunity(previous.exposure(),tick+40));
            }
            var opportunity=portableRepel.get(p);
            if(opportunity!=null&&tick>opportunity.expires()){portableRepel.remove(p);opportunity=null;}
            boolean direct=DarknessRules.lateExposure(previous.exposure())&&!previous.resolved();
            boolean ownPlacement=mayRepel&&(direct||opportunity!=null)&&LightPlacement.qualifies(p,repelLight,block,solar);
            var transition=DarknessDomain.step(previous,eligible,block,solar,
                    (PursuerAdaptation.day(level)-1)*24000L,balance,RANDOM,ownPlacement);
            var next=transition.state();
            if(transition.repel()||ownPlacement&&opportunity!=null){
                int repelExposure=transition.repel()?previous.exposure():opportunity.exposure();
                portableRepel.remove(p);
                DarknessMilestones.award(p,"not_yet");
                boolean manifested=PursuerRepulsion.present(p,repelExposure);
                LightPlacement.clear(p);retryAt.remove(p);surfaceTicks.remove(p);
                states.put(p,new State(DarknessDomain.State.initial(balance),active));
                if(manifested){
                    physicalLast.add(p);
                    sendPhysical(p,active,Math.max(block,solar),next.tolerance());
                }else if(ServerPlayNetworking.canSend(p,DarknessPayload.TYPE)){
                    ServerPlayNetworking.send(p,new DarknessPayload(active,0,Math.max(block,solar),balance.band(Math.max(block,solar)),next.tolerance(),balance.safeMin(),false,false,false));
                }
                System.out.println("[WTY DARKNESS] LIGHT REPEL at "+repelExposure+" ticks; physical="+manifested);
                continue;
            }
            boolean waiting=false;
            if(transition.fatal()){
                boolean spawned=false;
                if(!BlackoutEvents.suppresses(p)){
                    spawned=PursuerManifestations.spawn(p,true);
                    retryAt.put(p,tick+WhereLightEnds.RETRY_TICKS);
                }
                var decision=WhereLightEnds.atLimit(false,spawned);
                if(decision==WhereLightEnds.Limit.PHYSICAL){
                    states.put(p,initial());physicalLast.add(p);retryAt.remove(p);LightPlacement.clear(p);
                    sendPhysical(p,active,Math.max(block,solar),next.tolerance());
                    continue;
                }
                waiting=decision==WhereLightEnds.Limit.WAIT_FOR_BODY;
            }else retryAt.remove(p);
            states.put(p,new State(next,active));
            if(ServerPlayNetworking.canSend(p,DarknessPayload.TYPE)&&
                    (tick%5==0||old.active()!=active||previous.band()!=next.band()||
                    previous.partialPresence()!=next.partialPresence()||
                    previous.tolerance()!=next.tolerance()||
                    (previous.exposure()==0)!=(next.exposure()==0)||
                    (next.band()==DarknessDomain.DARK&&next.exposure()==TerrorCues.HUSH_TICK&&
                    previous.exposure()!=next.exposure())||(transition.fatal()&&!waiting)||previous.exposure()!=next.exposure()&&waiting||transition.repel())){
                ServerPlayNetworking.send(p,new DarknessPayload(active,next.exposure(),next.light(),
                        next.band(),next.tolerance(),balance.safeMin(),next.partialPresence(),false,waiting));
            }
            if(previous.exposure()<30&&next.exposure()>=30&&DarknessMilestones.introduce(p)&&
                    ServerPlayNetworking.canSend(p,DarknessIntroPayload.TYPE))
                ServerPlayNetworking.send(p,new DarknessIntroPayload(next.exposure()));
            if(transition.escape()&&opportunity==null)DarknessMilestones.award(p,"safe_for_now");

            if(transition.fatal()&&!waiting){
                states.put(p,initial());LightPlacement.clear(p);
                System.out.println("[WTY DARKNESS] Fatal exposure for "+p.getUUID());
                p.kill();
                if(!p.isAlive())DarknessMilestones.award(p,"too_late");
            }
        }
    }
}
