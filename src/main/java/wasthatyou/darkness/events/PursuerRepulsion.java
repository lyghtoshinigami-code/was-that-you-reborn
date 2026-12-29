package wasthatyou.darkness.events;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.DarknessRules;
import wasthatyou.darkness.LightRepelledPayload;

/** A brief, non-attacking physical appearance, only after successful repulsion or an explicit admin preview. */
public final class PursuerRepulsion {
    private PursuerRepulsion(){}
    public static void initialize(){
        CommandRegistrationCallback.EVENT.register((d,r,e)->d.register(Commands.literal("wtydark")
            .then(Commands.literal("repel").requires(s->s.hasPermission(2)).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                if(!p.isAlive()||BlackoutEvents.suppresses(p)){
                    p.sendSystemMessage(Component.literal("[WTY] Repulsion preview unavailable during an active blackout."));
                    return 0;
                }
                boolean visible=present(p,DarknessRules.FATAL_TICKS-1,true);
                p.sendSystemMessage(Component.literal(visible?"[WTY] Pursuer light repulsion preview.":"[WTY] No clear space in front: audio fallback only."));
                return visible?1:0;
            }))));
    }
    public static boolean present(ServerPlayer p,int previousExposure){return present(p,previousExposure,false);}
    private static boolean present(ServerPlayer p,int previousExposure,boolean manual){
        boolean reveal=manual||DreadDirector.repelRevealAllowed(p);
        var level=p.serverLevel();
        if(!BlackoutEvents.eventActive())PursuerManifestations.releaseNightPatrol();
        if(!reveal)return false;
        if(BlackoutEvents.eventActive()||PursuerManifestations.active(p)||BlackoutEvents.physicalFor(p))return false;
        // A busy manifestation controller forbids a second body, but not the audio fallback.
        ListeningEntity entity=ManifestationController.free()?spawnInFront(p):null;
        if(entity==null)System.out.println("[WTY LIGHT REPEL] no frontal body; occupied="+ManifestationController.form());
        if(entity!=null)PursuerManifestations.track(p,entity);
        if(entity==null&&ServerPlayNetworking.canSend(p,LightRepelledPayload.TYPE))
            ServerPlayNetworking.send(p,new LightRepelledPayload(previousExposure,entity==null?null:entity.position().add(0,1.6,0)));
        return entity!=null;
    }
    private static ListeningEntity spawnInFront(ServerPlayer p){
        var level=p.serverLevel();
        double yaw=Math.toRadians(p.getYRot());
        Vec3 forward=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        Vec3 side=new Vec3(forward.z,0,-forward.x);
        // Full-size first, compact only when the ordinary body cannot fit a two-block tunnel.
        for(boolean compact:new boolean[]{false,true})
        for(double distance:new double[]{3.0,2.4,1.8,3.8,4.5,1.4}){
            for(double offset:new double[]{0,-0.35,0.35,-0.75,0.75}){
                Vec3 point=p.position().add(forward.scale(distance)).add(side.scale(offset));
                for(int dy:new int[]{0,-1,1}){
                    BlockPos q=BlockPos.containing(point.x,p.getY()+dy,point.z);
                    if(!level.hasChunkAt(q)||!level.getBlockState(q.below()).isSolidRender(level,q.below()))continue;
                    var mob=EncounterEntities.LISTENER.create(level);
                    if(mob==null)return null;
                    if(compact)mob.compactRepelPreview();
                    double x=point.x,y=q.getY(),z=point.z;
                    float facing=(float)Math.toDegrees(Math.atan2(-(p.getX()-x),p.getZ()-z));
                    mob.moveTo(x,y,z,facing,0);
                    mob.setYBodyRot(facing);mob.setYHeadRot(facing);
                    var visible=level.clip(new ClipContext(p.getEyePosition(),new Vec3(x,y+(compact?1.1:1.55),z),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
                    if(visible.getType()!=HitResult.Type.MISS||!level.noCollision(mob)||level.containsAnyLiquid(mob.getBoundingBox())||
                        mob.getBoundingBox().intersects(p.getBoundingBox())){mob.discard();continue;}
                    mob.beginRepulsion(p);
                    if(level.addFreshEntity(mob)&&ManifestationController.owns(mob)){
                        System.out.println("[WTY LIGHT REPEL] frontal body at "+mob.blockPosition()+" compact="+compact);
                        return mob;
                    }
                    mob.discard();
                }
            }
        }
        return null;
    }
}
