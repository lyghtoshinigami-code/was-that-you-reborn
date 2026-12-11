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

public final class RebornAdvancements {
    private record Night(long time,boolean seen,boolean slept){}
    private static final Map<ServerPlayer,Night> nights=new IdentityHashMap<>();
    private RebornAdvancements(){}
    static void initialize(){
        ServerTickEvents.END_SERVER_TICK.register(RebornAdvancements::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->nights.clear());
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
            long time=p.serverLevel().getDayTime(), phase=Math.floorMod(time,24000L);
            boolean night=phase>=13000&&phase<23000;
            Night old=nights.get(p);
            boolean continuous=old!=null&&time>=old.time()&&(time-old.time()<=20||old.slept());
            if(continuous&&old.seen()&&!night && (phase>=23000||Math.floorDiv(time,24000)>Math.floorDiv(old.time(),24000)))
                award(p,"another_morning");
            nights.put(p,new Night(time,night&&(old==null||!continuous||old.seen()||night),
                night&&((continuous&&old.slept())||p.isSleeping())));
        }
    }
}
