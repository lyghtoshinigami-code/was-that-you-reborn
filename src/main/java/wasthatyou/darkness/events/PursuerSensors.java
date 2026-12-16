package wasthatyou.darkness.events;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.util.Mth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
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
    private final Long2IntOpenHashMap samples=new Long2IntOpenHashMap(64);
    private final FunctionalDynamicLight.ItemSamples items=new FunctionalDynamicLight.ItemSamples();
    private long sampleTick=Long.MIN_VALUE;
    private record FootSample(Vec3 position,long tick){}
    private final Map<UUID,FootSample> footsteps=new HashMap<>();
    record HeardStep(ServerPlayer player,Vec3 position){}
    PursuerSensors(ListeningEntity mob){this.mob=mob;samples.defaultReturnValue(-1);}

    private boolean clearRay(Vec3 end){
        return mob.level().clip(new ClipContext(mob.getEyePosition(),end,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,mob)).getType()==HitResult.Type.MISS;
    }
    private boolean visibleBody(ServerPlayer p){
        // Head and torso samples avoid losing sight when only the eye ray clips a block.
        return mob.hasLineOfSight(p)||clearRay(p.position().add(0,p.getBbHeight()*0.75,0))
                ||clearRay(p.position().add(0,p.getBbHeight()*0.45,0));
    }
    boolean track(ServerPlayer p,Predicate<ServerPlayer> eligible){
        if(p==null||mob.acousticOnly()||!eligible.test(p))return false;
        double distance=mob.distanceToSqr(p);
        return PursuerPerception.withinSight(distance,PursuerHuntRules.SIGHT_RANGE)
            &&PursuerPerception.canTrack(false,true,distance,visibleBody(p));
    }
    boolean acquire(ServerPlayer p,Predicate<ServerPlayer> eligible){
        if(p==null||mob.acousticOnly()||!eligible.test(p))return false;
        double distance=mob.distanceToSqr(p);
        if(!PursuerPerception.withinSight(distance,PursuerHuntRules.SIGHT_RANGE))return false;
        Vec3 direction=p.position().subtract(mob.position()).multiply(1,0,1);
        // Use horizontal head/body rotation, independent of pitch and idle animation.
        double head=Math.toRadians(mob.getYHeadRot()),body=Math.toRadians(mob.yBodyRot);
        Vec3 headForward=new Vec3(-Math.sin(head),0,Math.cos(head));
        Vec3 bodyForward=new Vec3(-Math.sin(body),0,Math.cos(body));
        Vec3 unit=direction.normalize();
        double dot=direction.lengthSqr()<0.000001?1:Math.max(unit.dot(headForward),unit.dot(bodyForward));
        // At close range peripheral awareness does not depend on the animated head yaw.
        return (distance<=36||dot>=PursuerHuntRules.VISION_DOT)&&visibleBody(p);
    }
    /** Keep a confirmed target while actually visible. A heard identity alone is not confirmation. */
    ServerPlayer visualTarget(ServerPlayer tracked,ServerPlayer heard,boolean scan,Predicate<ServerPlayer> eligible){
        if(track(tracked,eligible))return tracked;
        if(heard!=tracked&&acquire(heard,eligible))return heard;
        if(!scan||mob.acousticOnly()||!(mob.level() instanceof ServerLevel level))return null;
        ServerPlayer best=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(ServerPlayer p:level.players()){
            if(p==heard||p==tracked)continue;
            double d=mob.distanceToSqr(p);
            if(d<nearest&&acquire(p,eligible)){nearest=d;best=p;}
        }
        return best;
    }
    /** Backup for ordinary game footsteps, using sampled displacement only.
     * Never samples voice, never updates memory unless the walking sample is audible. */
    HeardStep walkingSound(Predicate<ServerPlayer> eligible){
        if(!(mob.level() instanceof ServerLevel level))return null;
        long now=level.getGameTime();
        var present=new HashSet<UUID>();
        HeardStep nearest=null;double best=Double.POSITIVE_INFINITY;
        for(ServerPlayer p:level.players()){
            if(!eligible.test(p))continue;
            Vec3 position=p.position();
            double distance=mob.position().distanceTo(position);
            if(distance>PursuerHuntRules.ACTION_HEARING*mob.hearingMultiplier())continue;
            UUID id=p.getUUID();present.add(id);
            FootSample prior=footsteps.put(id,new FootSample(position,now));
            if(prior==null||now-prior.tick()<1||now-prior.tick()>PursuerHuntRules.HEARING_SAMPLE_TICKS+2)continue;
            Vec3 delta=position.subtract(prior.position());
            // Server onGround may briefly be false at steps/slabs. Verify physical support as a fallback.
            boolean supported=p.onGround()||level.getBlockCollisions(p,p.getBoundingBox().move(0,-0.16,0)).iterator().hasNext();
            if(Math.abs(delta.y)>1.5||!PursuerPerception.walkingSample(true,p.isShiftKeyDown(),
                    supported&&!p.getAbilities().flying&&!p.isPassenger(),delta.horizontalDistanceSqr()))continue;
            double range=PursuerHuntRules.hearingRange(true,p.isSprinting())*mob.hearingMultiplier();
            if(distance<best&&PursuerPerception.canHear(true,true,distance,range)){
                nearest=new HeardStep(p,position);best=distance;
            }
        }
        footsteps.keySet().retainAll(present);
        return nearest;
    }
    // A sweep repeatedly crosses the same columns. Keep the hit path free
    // of bound method references, boxed keys and temporary BlockPos objects.
    private int light(long key){
        long now=mob.level().getGameTime();
        if(now!=sampleTick){samples.clear();sampleTick=now;}
        int known=samples.get(key);
        if(known>=0)return known;
        int value=sample(BlockPos.of(key));
        if(samples.size()<4096)samples.put(key,value);
        return value;
    }
    private int sample(BlockPos pos){
        if(!(mob.level() instanceof ServerLevel level)||!level.hasChunkAt(pos))return DarknessRuntime.safeLightThreshold();
        return DarknessRules.effectiveLight(FunctionalDynamicLight.blockLight(level,pos,items),
                level.getBrightness(LightLayer.SKY,pos),level.getDayTime());
    }
    private int column(double x,double y,double z){
        int bx=Mth.floor(x),by=Mth.floor(y),bz=Mth.floor(z);
        return Math.max(light(BlockPos.asLong(bx,by,bz)),light(BlockPos.asLong(bx,by+1,bz)));
    }
    int light(Vec3 pos){return column(pos.x,pos.y,pos.z);}
    double lightRadius(){return Math.max(.15,mob.getBbWidth()*.5-.04);}
    int bodyLight(Vec3 pos){
        double r=lightRadius();
        int value=light(pos);
        value=Math.max(value,column(pos.x-r,pos.y,pos.z-r));
        value=Math.max(value,column(pos.x-r,pos.y,pos.z+r));
        value=Math.max(value,column(pos.x+r,pos.y,pos.z-r));
        return Math.max(value,column(pos.x+r,pos.y,pos.z+r));
    }
    int playerLight(ServerPlayer p){
        return Math.max(light(p.blockPosition().asLong()),light(BlockPos.containing(p.getEyePosition()).asLong()));
    }
}
