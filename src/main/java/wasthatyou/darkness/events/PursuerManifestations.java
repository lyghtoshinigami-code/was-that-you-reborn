package wasthatyou.darkness.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.DarknessRules;

/** Owns the physical handoff, not the abstract exposure timer. Server-thread only. */
public final class PursuerManifestations {
    private record Encounter(ServerPlayer owner,ListeningEntity entity,long patrolUntil){}
    private static final Map<UUID,Encounter> active=new HashMap<>();
    private static final Map<UUID,String> nightStatus=new HashMap<>();
    private PursuerManifestations(){}
    public static void clear(){
        for(var e:active.values())e.entity().discard();
        active.clear();nightStatus.clear();
    }
    public static void retain(MinecraftServer server){
        nightStatus.keySet().removeIf(id->server.getPlayerList().getPlayer(id)==null);
        active.entrySet().removeIf(entry->{
            var e=entry.getValue();var p=e.owner();
            boolean end=server.getPlayerList().getPlayer(entry.getKey())!=p||!p.isAlive()||p.isCreative()||p.isSpectator()
                    ||p.isSleeping()||p.hasDisconnected()||p.level()!=e.entity().level()
                    ||p.distanceToSqr(e.entity())>(e.entity().repelling()?32*32:PursuerHuntRules.ROAM_RADIUS*PursuerHuntRules.ROAM_RADIUS)||!e.entity().isAlive()||BlackoutEvents.suppresses(p)
                    ||e.entity().nightEncounter()&&!NocturnalPresenceRules.night(p.serverLevel().getDayTime())
                    ||e.entity().nightPatrol()&&p.serverLevel().getGameTime()>=e.patrolUntil();
            if(end){if(e.entity().level() instanceof net.minecraft.server.level.ServerLevel l)DreadDirector.finishPhysical(p,l);e.entity().discard();}
            else if(!e.entity().repelling())e.entity().followRegion(p);
            return end;
        });
    }
    public static boolean active(ServerPlayer p){
        var e=active.get(p.getUUID());
        return e!=null&&e.owner()==p&&e.entity().isAlive()&&e.entity().level()==p.level();
    }
    public static boolean ambient(ServerPlayer p){
        return active(p)&&active.get(p.getUUID()).entity().nightPatrol();
    }
    /** Actual nighttime patrol assigned to this player; not an abstract sound or somebody else's body. */
    public static boolean patrollingNear(ServerPlayer p,double radius){
        if(!ambient(p))return false;
        var mob=active.get(p.getUUID()).entity();
        return !mob.comparisonPreview()&&mob.distanceToSqr(p)<=radius*radius;
    }
    static void track(ServerPlayer p,ListeningEntity entity){
        if(active(p))return;
        entity.markTemporary();long until=entity.nightPatrol()?p.serverLevel().getGameTime()+DreadRefinementRules.patrolDuration(p.getRandom()::nextInt):Long.MAX_VALUE;
        active.put(p.getUUID(),new Encounter(p,entity,until));DreadDirector.notePhysical(p);
    }
    public static boolean near(ServerPlayer p,double radius){
        return active.values().stream().anyMatch(e->e.entity().isAlive()&&e.entity().level()==p.level()&&e.entity().distanceToSqr(p)<=radius*radius);
    }
    public static boolean spawn(ServerPlayer p,boolean cave){
        return spawn(p,cave,false);
    }
    static boolean spawnNight(ServerPlayer p){
        String reason=!NocturnalPresenceRules.night(p.serverLevel().getDayTime())?"outside night":
                active(p)&&ambient(p)?"already patrolling":!ManifestationController.free()?"encounter occupied":
                BlackoutEvents.eventActive()?"special event active":"searching safe terrain";
        nightStatus.put(p.getUUID(),reason);
        if(!NocturnalPresenceRules.night(p.serverLevel().getDayTime()))return false;
        boolean ok=spawn(p,false,true);
        if(ok)nightStatus.put(p.getUUID(),"patrol active");
        else if(reason.equals("searching safe terrain"))nightStatus.put(p.getUUID(),"no safe concealed spawn / route");
        return ok;
    }
    static String nightStatus(ServerPlayer p){return nightStatus.getOrDefault(p.getUUID(),"not attempted");}
    /** Only an ambient body can yield its slot to a special event. */
    static void releaseNightPatrol(){
        active.entrySet().removeIf(entry->{
            var mob=entry.getValue().entity();
            if(!mob.nightPatrol())return false;
            if(mob.level() instanceof net.minecraft.server.level.ServerLevel l)DreadDirector.finishPhysical(entry.getValue().owner(),l);
            mob.discard();return true;
        });
    }
    private static boolean spawn(ServerPlayer p,boolean cave,boolean night){
        boolean handoff=cave&&!night&&ManifestationController.availableForEvent();
        if(active(p)&&!handoff)return ambient(p)==night;
        if((!handoff&&!ManifestationController.free())||BlackoutEvents.eventActive()){ManifestationController.requestHumanoidExit();return false;}
        var level=p.serverLevel();
        if(!level.dimension().equals(Level.OVERWORLD))return false;
        Vec3 eye=p.getEyePosition(),look=p.getLookAngle();
        int routeBudget=night?24:12;
        double start=level.random.nextDouble()*Math.PI*2;
        // Search a bounded annulus, without loading chunks or teleporting a failed body.
        for(int radius:(night?new int[]{8,12,16,20}:cave?new int[]{5,7,9}:new int[]{3,4,5,7,9}))for(int i=0;i<12;i++){
            double a=start+i*Math.PI/6;
            var base=p.blockPosition().offset((int)Math.round(Math.cos(a)*radius),0,(int)Math.round(Math.sin(a)*radius));
            if(!level.hasChunkAt(base))continue;
            var offsets=new java.util.LinkedHashSet<Integer>();
            for(int dy:night?new int[]{0,1,-1,2,-2,3,-3,4,-4,6,-6}:new int[]{0,1,-1,2,-2})offsets.add(dy);
            if(night){
                int surface=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,base.getX(),base.getZ())-base.getY();
                if(Math.abs(surface)<=16){offsets.add(surface);offsets.add(surface+1);offsets.add(surface-1);}
            }
            for(int dy:offsets){
                BlockPos q=base.above(dy);
                if(!level.hasChunkAt(q)||!level.hasChunkAt(q.below())||
                    !level.getBlockState(q.below()).isSolidRender(level,q.below()))continue;
                Vec3 pos=Vec3.atBottomCenterOf(q);
                Vec3 direction=pos.add(0,1.4,0).subtract(eye);
                if(direction.lengthSqr()<9||direction.normalize().dot(look)>0.20)continue;
                if(!night){
                    int block=wasthatyou.darkness.FunctionalDynamicLight.blockLight(level,q);
                    int sky=level.getBrightness(LightLayer.SKY,q);
                    if(DarknessRules.effectiveLight(block,sky,level.getDayTime())>0)continue;
                }
                // Cavern candidate must fit a generous open pocket, not a narrow shaft.
                if(cave&&!chamber(level,q))continue;
                var mob=EncounterEntities.LISTENER.create(level);
                if(mob==null)return false;
                mob.moveTo(pos.x,pos.y,pos.z,(float)Math.toDegrees(Math.atan2(-(p.getX()-pos.x),p.getZ()-pos.z)),0);
                if(!level.noCollision(mob)||level.containsAnyLiquid(mob.getBoundingBox())||
                    mob.getBoundingBox().intersects(p.getBoundingBox())||seenByOtherPlayer(level,p,pos)){mob.discard();continue;}
                // Before asking GroundPathNavigation for a path, put an actually supported
                // newly-created mob into its grounded state. An un-ticked body otherwise
                // looks airborne to the pathfinder and every candidate may be rejected.
                mob.setYBodyRot(mob.getYRot());mob.setYHeadRot(mob.getYRot());
                if(!PursuerTerrain.bodySupported(mob,pos)||night&&!PursuerTerrain.stable(mob,pos)){
                    mob.discard();continue;
                }
                mob.setOnGround(true);
                // The route probe is territorial, not a target or sensory sample.
                mob.bind(new BlackoutRegion(p.blockPosition().getX(),p.blockPosition().getY(),p.blockPosition().getZ(),PursuerHuntRules.ROAM_RADIUS,PursuerHuntRules.ROAM_HEIGHT));
                mob.markTemporary();mob.markNatural();
                if(night)mob.beginNightPatrol(p);
                if(night){
                    // A night stalker needs local roaming space, not a route inside a sealed house.
                    // Prefer a verified clear flat leg; on uneven terrain use a bounded local path probe.
                    if(!nightWalkable(mob,pos)){
                        boolean roamable=false;
                        for(int[] offset:new int[][]{{4,0},{-4,0},{0,4},{0,-4}}){
                            var at=q.offset(offset[0],0,offset[1]);
                            if(!level.hasChunkAt(at))continue;
                            if(routeBudget<=0)break;
                            routeBudget--;
                            var local=mob.getNavigation().createPath(at,1);
                            if(local!=null&&local.getNodeCount()>=2){roamable=true;break;}
                        }
                        if(!roamable){mob.discard();continue;}
                    }
                }else{
                    if(routeBudget--<=0){mob.discard();return false;}
                    var path=mob.getNavigation().createPath(p.blockPosition(),0);
                    if(cave&&(path==null||!path.canReach())){mob.discard();continue;}
                    if(!cave&&(path==null||path.getNodeCount()<2)){mob.discard();continue;}
                }
                if(handoff)releaseNightPatrol();
                if(level.addFreshEntity(mob)&&ManifestationController.owns(mob)){track(p,mob);if(night)System.out.println("[WTY NIGHT] Pursuer manifested at "+q.toShortString());return true;}
                mob.discard();
            }
        }
        return false;
    }
    private static boolean nightWalkable(ListeningEntity mob,Vec3 pos){
        for(int[] offset:new int[][]{{3,0},{-3,0},{0,3},{0,-3}}){
            Vec3 next=pos.add(offset[0],0,offset[1]);
            if(PursuerTerrain.stable(mob,next)&&PursuerTerrain.flatClear(mob,pos,next,true)&&
                    PursuerTerrain.unoccupied(mob,pos,next))return true;
        }
        return false;
    }
    private static boolean seenByOtherPlayer(net.minecraft.server.level.ServerLevel level,ServerPlayer owner,Vec3 pos){
        for(var other:level.players())if(other!=owner&&other.isAlive()&&!other.isSpectator()&&other.distanceToSqr(pos)<64*64){
            Vec3 delta=pos.add(0,1.8,0).subtract(other.getEyePosition());
            if(delta.normalize().dot(other.getLookAngle())>=0.20&&level.clip(new net.minecraft.world.level.ClipContext(other.getEyePosition(),pos.add(0,1.8,0),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,other)).getType()==net.minecraft.world.phys.HitResult.Type.MISS)return true;
        }
        return false;
    }
    private static boolean chamber(net.minecraft.server.level.ServerLevel level,BlockPos center){
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<3;y++){
            var q=center.offset(x,y,z);
            if(!level.hasChunkAt(q)||!level.getBlockState(q).getCollisionShape(level,q).isEmpty())return false;
        }
        return true;
    }
}
