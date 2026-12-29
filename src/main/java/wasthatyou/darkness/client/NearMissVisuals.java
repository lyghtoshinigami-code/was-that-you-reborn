package wasthatyou.darkness.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.NearMissVisualPayload;

/** An isolated transient vanilla render entity, never sent back or saved to the server. */
final class NearMissVisuals {
    private NearMissVisuals(){}
    private static final int ID=-1_923_731_411;
    private static ClientLevel world;
    private static Entity image;
    private static Vec3 origin,velocity;
    private static int remaining,age;
    static void clear(){
        if(world!=null&&image!=null&&world.getEntity(image.getId())==image)
            world.removeEntity(image.getId(),Entity.RemovalReason.DISCARDED);
        world=null;image=null;remaining=age=0;origin=velocity=null;
    }
    static void accept(Minecraft mc,NearMissVisualPayload p,boolean enabled){
        if(p.kind()==NearMissVisualPayload.STOP){clear();return;}
        if(!enabled||mc.level==null||mc.player==null||!mc.player.isAlive()||mc.player.isSpectator()||mc.player.isCreative()
            ||p.ticks()<1||p.ticks()>100||!Double.isFinite(p.x())||!Double.isFinite(p.y())||!Double.isFinite(p.z())
            ||!Double.isFinite(p.dx())||!Double.isFinite(p.dz())||Math.abs(p.dx())>.1||Math.abs(p.dz())>.1)return;
        Vec3 pos=new Vec3(p.x(),p.y(),p.z());
        double range=mc.player.distanceToSqr(pos);
        if(range<9*9||range>24*24||(p.kind()!=NearMissVisualPayload.NAME&&p.kind()!=NearMissVisualPayload.BOAT))return;
        clear();if(mc.level.getEntity(ID)!=null)return;
        Entity render=p.kind()==NearMissVisualPayload.NAME?EntityType.ARMOR_STAND.create(mc.level):EntityType.BOAT.create(mc.level);
        if(render==null)return;
        render.setId(ID);render.setPos(pos.x,pos.y,pos.z);render.setNoGravity(true);render.noPhysics=true;
        render.setInvulnerable(true);render.setSilent(true);
        if(p.kind()==NearMissVisualPayload.NAME){
            render.setInvisible(true);render.setCustomName(Component.literal("unknown_"));render.setCustomNameVisible(true);
        }else render.setYRot((float)(Math.toDegrees(Math.atan2(p.dz(),p.dx()))-90));
        world=mc.level;image=render;origin=pos;velocity=new Vec3(p.dx(),0,p.dz());remaining=p.ticks();age=0;
        world.addEntity(render);
    }
    static void tick(Minecraft mc,boolean enabled){
        if(image==null)return;
        if(!enabled||world!=mc.level||mc.player==null||!mc.player.isAlive()||mc.player.isSleeping()
            ||mc.player.isSpectator()||mc.player.isCreative()||world.getEntity(ID)!=image||--remaining<=0
            ||mc.player.distanceToSqr(image)<=7*7||mc.player.distanceToSqr(image)>26*26){clear();return;}
        Vec3 at=origin.add(velocity.scale(++age));image.setPos(at.x,at.y,at.z);image.setDeltaMovement(Vec3.ZERO);
    }
}
