package wasthatyou.fragilelight;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerManifestations;

public final class RebornAdvancements {
    private static final Map<ServerPlayer,AnotherMorningRules.Attempt> nights=new IdentityHashMap<>();
    private RebornAdvancements(){}
    static void initialize(){
        ServerTickEvents.END_SERVER_TICK.register(RebornAdvancements::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity,source,baseDamage,damage,blocked)->{
            if(!(entity instanceof ServerPlayer p)||!eligible(p)||!p.serverLevel().dimension().equals(Level.OVERWORLD))return;
            var attacker=source.getEntity() instanceof ListeningEntity mob?mob:
                source.getDirectEntity() instanceof ListeningEntity direct?direct:null;
            if(attacker==null||attacker.comparisonPreview()||!(baseDamage>0||damage>0||blocked))return;
            long time=p.serverLevel().getDayTime();
            if(AnotherMorningRules.night(time))nights.put(p,AnotherMorningRules.attacked(nights.get(p),time));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->nights.remove(handler.player));
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->{
            // Native award is idempotent; never revoke or reannounce completed progress.
            award(handler.player,"root");
            wasthatyou.darkness.DarknessMilestones.restoreIntroduction(handler.player);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(RebornAdvancements::checkRegistry);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server,manager,success)->{
            if(success){
                checkRegistry(server);
                for(ServerPlayer player:server.getPlayerList().getPlayers()){
                    award(player,"root");
                    wasthatyou.darkness.DarknessMilestones.restoreIntroduction(player);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s->nights.clear());
    }
    private static void checkRegistry(MinecraftServer server){
        String[] ids={"root","before_nightfall","something_is_wrong","not_yet","safe_for_now","too_late","another_morning","under_the_weather","a_little_warmer","powerless","not_a_sound","adaptation"};
        int loaded=0;
        for(String id:ids){
            if(server.getAdvancements().get(FragileBlocks.id("reborn/"+id))!=null)loaded++;
            else System.err.println("[WTY ADVANCEMENTS] Missing reborn/"+id+" (check data pack loading errors)");
        }
        System.out.println("[WTY ADVANCEMENTS] "+loaded+"/"+ids.length+" native advancements loaded");
    }
    public static void award(ServerPlayer p,String name){
        var advancement=p.serverLevel().getServer().getAdvancements().get(FragileBlocks.id("reborn/"+name));
        if(advancement!=null)p.getAdvancements().award(advancement,"event");
    }
    static boolean eligible(ServerPlayer p){
        return p.isAlive()&&!p.isCreative()&&!p.isSpectator();
    }
    static void witness(ServerLevel level,BlockPos pos,String name){
        for(ServerPlayer p:level.players())
            if(eligible(p)&&p.distanceToSqr(pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5)<=16*16)
                award(p,name);
    }
    private static void tick(MinecraftServer server){
        var players=server.getPlayerList().getPlayers();
        nights.keySet().retainAll(players);
        for(ServerPlayer p:players){
            if(!eligible(p)||!p.serverLevel().dimension().equals(Level.OVERWORLD)){nights.remove(p);continue;}
            long time=p.serverLevel().getDayTime();
            var old=nights.get(p);
            if(AnotherMorningRules.survived(old,time))award(p,"another_morning");
            if(!AnotherMorningRules.night(time)){nights.remove(p);continue;}
            boolean grabbed=p.getVehicle() instanceof ListeningEntity mob&&!mob.comparisonPreview();
            boolean patrolling=PursuerManifestations.patrollingNear(p,20);
            nights.put(p,AnotherMorningRules.sample(old,time,patrolling,grabbed,p.isSleeping()));
        }
    }
}
