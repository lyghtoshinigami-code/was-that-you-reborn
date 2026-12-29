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
    private static final Map<ServerPlayer,Integer> retryAt=new IdentityHashMap<>(),surfaceTicks=new IdentityHashMap<>(),surfaceThreshold=new IdentityHashMap<>();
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
        PayloadTypeRegistry.playS2C().register(PresencePulsePayload.TYPE,PresencePulsePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NearMissVisualPayload.TYPE,NearMissVisualPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DarknessIntroPayload.TYPE,DarknessIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DarknessPayload.TYPE, DarknessPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LightRepelledPayload.TYPE, LightRepelledPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(DarknessRuntime::update);
        ServerLifecycleEvents.SERVER_STARTED.register(server-> { balance=DarknessBalanceConfig.load(); PursuerAdaptation.loadOptions(); states.clear();physicalLast.clear();retryAt.clear();surfaceTicks.clear();surfaceThreshold.clear();PursuerManifestations.clear();wasthatyou.darkness.events.Omnipresence.clear();LightPlacement.clear();tick=0;
            System.out.println("[WTY DARKNESS] "+VERSION+" loaded: "+balance); });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { states.clear();physicalLast.clear();retryAt.clear();surfaceTicks.clear();surfaceThreshold.clear();PursuerManifestations.clear();wasthatyou.darkness.events.Omnipresence.clear();LightPlacement.clear(); tick = 0; });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("wtydark")
                .then(Commands.literal("status").requires(source -> source.hasPermission(2)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    State state = states.getOrDefault(p, initial());
                    var d=state.domain();
                    String status="[WTY DARKNESS "+VERSION+"] active=" +
                        state.active + " exposure=" + d.exposure() + "/" + DarknessRules.FATAL_TICKS +
                        " light="+d.light()+" band="+switch(d.band()){
                            case DarknessDomain.DARK -> "DARK"; case DarknessDomain.CLOSE -> "CLOSE";
                            case DarknessDomain.PERIPHERAL -> "PERIPHERAL"; case DarknessDomain.DISTANT -> "DISTANT";
                            default -> "SAFE";
                        }+" tolerance="+d.tolerance()+
                        " presence="+d.partialPresence()+" omnipresence="+wasthatyou.darkness.events.Omnipresence.status(p)+" cooldown="+d.cooldown()+
                        " stage=" + DarknessRules.stage(d.exposure());
                    p.sendSystemMessage(net.minecraft.network.chat.Component.literal(status));
                    System.out.println(status);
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
        states.keySet().retainAll(players);physicalLast.retainAll(players);retryAt.keySet().retainAll(players);surfaceTicks.keySet().retainAll(players);surfaceThreshold.keySet().retainAll(players);
        PursuerManifestations.retain(server);wasthatyou.darkness.events.Omnipresence.retain(server);LightPlacement.retain(players);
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
            boolean physical=eligible&&WhereLightEnds.takesExposure(PursuerManifestations.active(p),
                    PursuerManifestations.ambient(p),BlackoutEvents.physicalFor(p)||BlackoutEvents.silence(p));
            if(physical){
                wasthatyou.darkness.events.Omnipresence.tick(p,Math.max(block,solar),0,false,true);
                boolean first=physicalLast.add(p);retryAt.remove(p);surfaceTicks.remove(p);surfaceThreshold.remove(p);LightPlacement.clear(p);
                states.put(p,initial());
                if(first||tick%5==0)sendPhysical(p,active,Math.max(block,solar),PursuerAdaptation.tolerance(level));
                continue;
            }
            if(physicalLast.remove(p)){
                // A completed physical encounter never releases a queued fatal tick.
                old=initial();previous=old.domain();states.put(p,old);retryAt.remove(p);
            }
            if(!eligible){LightPlacement.clear(p);wasthatyou.darkness.events.Omnipresence.reset(p);}
            // Surface exposure is opportunistic and randomized, never TRUE DARKNESS.
            int terrain=eligible?level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,feet.getX(),feet.getZ()):Integer.MAX_VALUE;
            boolean surface=eligible&&WhereLightEnds.surface(feet.getY(),terrain,level.getBrightness(LightLayer.SKY,feet));
            if(eligible&&wasthatyou.darkness.events.Omnipresence.tick(p,Math.max(block,solar),previous.exposure(),surface,false)){
                states.put(p,initial());physicalLast.add(p);retryAt.remove(p);surfaceTicks.remove(p);surfaceThreshold.remove(p);LightPlacement.clear(p);
                DarknessMilestones.introduce(p);sendPhysical(p,active,Math.max(block,solar),PursuerAdaptation.tolerance(level));continue;
            }
            if(surface){
                
                boolean eligibleHunt=wasthatyou.darkness.events.DreadDirector.opportunisticPhysicalAllowed(p)&&!BlackoutEvents.suppresses(p)&&Math.max(block,solar)==0;
                int threshold=eligibleHunt?surfaceThreshold.computeIfAbsent(p,q->wasthatyou.darkness.events.DreadRefinementRules.surfaceDelay(RANDOM::nextInt)):WhereLightEnds.SURFACE_TICKS;
                int exposure=WhereLightEnds.surfaceExposure(surfaceTicks.getOrDefault(p,0),Math.max(block,solar),!eligibleHunt,threshold);
                surfaceTicks.put(p,exposure);
                if(exposure==0){retryAt.remove(p);surfaceThreshold.remove(p);}
                if(eligibleHunt&&exposure>=threshold&&!PursuerManifestations.ambient(p)&&tick>=retryAt.getOrDefault(p,0)){
                    retryAt.put(p,tick+200+RANDOM.nextInt(201));
                    if(PursuerManifestations.spawn(p,false)){
                        surfaceTicks.remove(p);surfaceThreshold.remove(p);retryAt.remove(p);physicalLast.add(p);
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
            if(surfaceTicks.remove(p)!=null)retryAt.remove(p);surfaceThreshold.remove(p);
            // Cave rescue is a light transition, regardless of whether it comes from
            // a placed torch or functional held/dropped light. Never use client lightmap values.
            boolean mayRepel=eligible&&!BlackoutEvents.suppresses(p);
            if(mayRepel&&previous.exposure()>=300)
                wasthatyou.darkness.events.ManifestationController.requestHumanoidExit();
            var transition=DarknessDomain.step(previous,eligible,block,solar,
                    (PursuerAdaptation.day(level)-1)*24000L,balance,RANDOM,mayRepel);
            var next=transition.state();
            if(transition.repel()){
                int repelExposure=previous.exposure();
                DarknessMilestones.award(p,"not_yet");
                boolean manifested=PursuerRepulsion.present(p,repelExposure);
                LightPlacement.clear(p);retryAt.remove(p);surfaceTicks.remove(p);surfaceThreshold.remove(p);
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
                if(!BlackoutEvents.suppresses(p)&&tick>=retryAt.getOrDefault(p,0)){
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
            if(transition.escape())DarknessMilestones.award(p,"safe_for_now");

            if(transition.fatal()&&!waiting){
                states.put(p,initial());LightPlacement.clear(p);
                System.out.println("[WTY DARKNESS] Fatal exposure for "+p.getUUID());
                p.kill();
                if(!p.isAlive())DarknessMilestones.award(p,"too_late");
            }
        }
    }
}
