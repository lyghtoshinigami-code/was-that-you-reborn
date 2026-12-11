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
import net.minecraft.world.level.levelgen.Heightmap;

/** Server-authoritative exposure. No dependency on the speech runtime. */
public final class DarknessRuntime {
    private record State(DarknessDomain.State domain,boolean active) {}
    private static final Map<ServerPlayer, State> states = new IdentityHashMap<>();
    private static int tick;
    private static final java.util.Set<ServerPlayer> physicalLast=java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ServerPlayer,Integer> retryAt=new IdentityHashMap<>();
    private static DarknessDomain.Balance balance=DarknessDomain.DEFAULT;
    private static final java.util.Random RANDOM=new java.util.Random();
    private static final String VERSION="ENCOUNTERS-1";
    private static State initial(){return new State(DarknessDomain.State.initial(balance),false);}
    private DarknessRuntime() {}
    public static int safeLightThreshold(){return balance.safeMin();}
    static int placementThreshold(ServerPlayer p){
        var state=states.get(p);
        return !PursuerManifestations.active(p)&&!BlackoutEvents.physicalFor(p)&&!BlackoutEvents.suppresses(p)&&state!=null&&state.active()&&p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&
            state.domain().band()!=DarknessDomain.SAFE&&!state.domain().resolved()&&
            DarknessRules.lateExposure(state.domain().exposure())?balance.safeMin():0;
    }

    public static void initialize() {
        BlackoutEvents.initialize();
        PursuerRepulsion.initialize();
        PayloadTypeRegistry.playS2C().register(DarknessIntroPayload.TYPE,DarknessIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DarknessPayload.TYPE, DarknessPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LightRepelledPayload.TYPE, LightRepelledPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(DarknessRuntime::update);
        ServerLifecycleEvents.SERVER_STARTED.register(server-> { balance=DarknessBalanceConfig.load(); states.clear();physicalLast.clear();retryAt.clear();PursuerManifestations.clear();LightPlacement.clear();tick=0;
            System.out.println("[WTY DARKNESS] "+VERSION+" loaded: "+balance); });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { states.clear();physicalLast.clear();retryAt.clear();PursuerManifestations.clear();LightPlacement.clear(); tick = 0; });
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

    private static void sendPhysical(ServerPlayer p,boolean active,int light,int tolerance){
        if(ServerPlayNetworking.canSend(p,DarknessPayload.TYPE))
            ServerPlayNetworking.send(p,new DarknessPayload(active,0,light,balance.band(light),tolerance,balance.safeMin(),false,true,false));
    }
    private static void update(MinecraftServer server) {
        tick++;
        var players = server.getPlayerList().getPlayers();
        states.keySet().retainAll(players);physicalLast.retainAll(players);retryAt.keySet().retainAll(players);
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
                block=Math.max(level.getBrightness(LightLayer.BLOCK,feet),level.getBrightness(LightLayer.BLOCK,eyes));
                if(BlackoutEvents.suppresses(p))block=0;
                int sky=Math.max(level.getBrightness(LightLayer.SKY,feet),level.getBrightness(LightLayer.SKY,eyes));
                solar=DarknessRules.effectiveSky(sky,level.getDayTime());
            }
            State old=states.getOrDefault(p,initial());
            var previous=old.domain();
            boolean physical=eligible&&(PursuerManifestations.active(p)||BlackoutEvents.physicalFor(p)||BlackoutEvents.silence(p));
            if(physical){
                boolean first=physicalLast.add(p);retryAt.remove(p);LightPlacement.clear(p);
                states.put(p,initial());
                if(first||tick%5==0)sendPhysical(p,active,Math.max(block,solar),balance.tolerance(server.overworld().getGameTime()));
                continue;
            }
            if(physicalLast.remove(p)){
                // A completed physical encounter never releases a queued fatal tick.
                old=initial();previous=old.domain();states.put(p,old);retryAt.remove(p);
            }
            if(!eligible)LightPlacement.clear(p);
            boolean ownPlacement=eligible&&!BlackoutEvents.suppresses(p)&&LightPlacement.qualifies(p,balance.safeMin(),block,solar);
            var transition=DarknessDomain.step(previous,eligible,block,solar,
                    server.overworld().getGameTime(),balance,RANDOM,ownPlacement);
            var next=transition.state();
            boolean waiting=false;
            if(transition.fatal()){
                int terrain=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,feet.getX(),feet.getZ());
                boolean surface=WhereLightEnds.surface(feet.getY(),terrain,level.getBrightness(LightLayer.SKY,feet));
                boolean spawned=false;
                if(!BlackoutEvents.suppresses(p)&&(!surface||tick>=retryAt.getOrDefault(p,0))){
                    spawned=PursuerManifestations.spawn(p,!surface);
                    retryAt.put(p,tick+WhereLightEnds.RETRY_TICKS);
                }
                var decision=WhereLightEnds.atLimit(surface,spawned);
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
                    previous.exposure()!=next.exposure())||transition.fatal()||transition.repel())){
                ServerPlayNetworking.send(p,new DarknessPayload(active,next.exposure(),next.light(),
                        next.band(),next.tolerance(),balance.safeMin(),next.partialPresence(),false,waiting));
            }
            if(previous.exposure()<30&&next.exposure()>=30&&DarknessMilestones.introduce(p)&&
                    ServerPlayNetworking.canSend(p,DarknessIntroPayload.TYPE))
                ServerPlayNetworking.send(p,new DarknessIntroPayload(next.exposure()));
            if(transition.escape())DarknessMilestones.award(p,"safe_for_now");
            if(transition.repel()){
                PursuerRepulsion.present(p,previous.exposure());
                DarknessMilestones.award(p,"not_yet");
            }
            if(transition.fatal()&&!waiting){
                states.put(p,initial());LightPlacement.clear(p);
                System.out.println("[WTY DARKNESS] Fatal exposure for "+p.getUUID());
                p.kill();
                if(!p.isAlive())DarknessMilestones.award(p,"too_late");
            }
        }
    }
}
