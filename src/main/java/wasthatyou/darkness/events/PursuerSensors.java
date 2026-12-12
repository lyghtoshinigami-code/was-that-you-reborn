package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.DarknessRuntime;
import wasthatyou.darkness.FunctionalDynamicLight;

/** Read-only server sensors. No navigation, animation, memory mutation or behavior decisions. */
final class PursuerSensors {
    private final ListeningEntity mob;
    private final Map<BlockPos,Integer> samples=new HashMap<>();
    private long sampleTick=Long.MIN_VALUE;
    PursuerSensors(ListeningEntity mob){this.mob=mob;}

    boolean track(ServerPlayer p,Predicate<ServerPlayer> eligible){
        return p!=null&&!mob.acousticOnly()&&eligible.test(p)
            &&PursuerPerception.canTrack(false,true,mob.distanceToSqr(p),mob.hasLineOfSight(p));
    }
    boolean acquire(ServerPlayer p,Predicate<ServerPlayer> eligible){
        if(p==null||mob.acousticOnly()||!eligible.test(p))return false;
        double distance=mob.distanceToSqr(p);
        if(!PursuerPerception.withinSight(distance,PursuerHuntRules.SIGHT_RANGE))return false;
        Vec3 direction=p.getEyePosition().subtract(mob.getEyePosition());
        double dot=direction.lengthSqr()<0.000001?1:direction.normalize().dot(mob.getLookAngle());
        return PursuerPerception.canAcquire(false,true,distance,mob.hasLineOfSight(p),dot);
    }
    /** Keep a confirmed target while actually visible. A heard identity alone is not confirmation. */
    ServerPlayer visualTarget(ServerPlayer tracked,ServerPlayer heard,boolean scan,Predicate<ServerPlayer> eligible){
        if(track(tracked,eligible))return tracked;
        if(acquire(heard,eligible))return heard;
        if(!scan||mob.acousticOnly()||!(mob.level() instanceof ServerLevel level))return null;
        ServerPlayer best=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(ServerPlayer p:level.players()){
            double d=mob.distanceToSqr(p);
            if(d<nearest&&acquire(p,eligible)){nearest=d;best=p;}
        }
        return best;
    }
    int light(BlockPos pos){
        long now=mob.level().getGameTime();
        if(now!=sampleTick){samples.clear();sampleTick=now;}
        return samples.computeIfAbsent(pos.immutable(),this::sample);
    }
    private int sample(BlockPos pos){
        if(!(mob.level() instanceof ServerLevel level)||!level.hasChunkAt(pos))return DarknessRuntime.safeLightThreshold();
        return DarknessRules.effectiveLight(FunctionalDynamicLight.blockLight(level,pos),
                level.getBrightness(LightLayer.SKY,pos),level.getDayTime());
    }
    int light(Vec3 pos){
        return Math.max(light(BlockPos.containing(pos.x,pos.y,pos.z)),light(BlockPos.containing(pos.x,pos.y+1,pos.z)));
    }
    int bodyLight(Vec3 pos){
        double r=Math.max(0.15,mob.getBbWidth()*0.5-0.04);
        int value=light(pos);
        for(double x:new double[]{-r,r})for(double z:new double[]{-r,r})
            value=Math.max(value,light(pos.add(x,0,z)));
        return value;
    }
    int playerLight(ServerPlayer p){
        return Math.max(light(p.blockPosition()),light(BlockPos.containing(p.getEyePosition())));
    }
}
