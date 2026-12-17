package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Debug-only pair of stationary, non-combat bodies. Does not own the natural encounter slot. */
final class PursuerComparison {
    private PursuerComparison(){}
    static boolean spawnTraversal(ServerPlayer p,String clip){
        int id=PursuerAnimationCatalog.id(clip);
        if(id==0||!PursuerV9Assets.available()||!PursuerV9Assets.traversalAnimations()||(id>9&&!PursuerV9Assets.fullAnimations())){
            p.sendSystemMessage(Component.literal("Clipe desconhecido ou assets Feral Traversal não instalados."));return false;
        }
        if(!ManifestationController.free()||BlackoutEvents.eventActive()){
            p.sendSystemMessage(Component.literal("Use /wtydark stop antes do preview."));return false;
        }
        var level=p.serverLevel();
        float yaw=p.getYRot();
        double angle=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(angle),0,Math.cos(angle));
        for(int distance:new int[]{9,11,13})for(int dy:new int[]{0,1,-1,2,-2}){
            BlockPos pos=BlockPos.containing(p.position().add(forward.scale(distance)).add(0,dy,0));
            if(!level.hasChunkAt(pos)||!level.getBlockState(pos.below()).isSolidRender(level,pos.below()))continue;
            var mob=EncounterEntities.LISTENER.create(level);
            if(mob==null)return false;
            mob.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,yaw+180,0);
            mob.prepareComparison(true,yaw+180);mob.prepareTraversalPreview(id);
            if(!level.noCollision(mob)||level.containsAnyLiquid(mob.getBoundingBox())||mob.getBoundingBox().intersects(p.getBoundingBox())){
                mob.discard();continue;
            }
            if(level.addFreshEntity(mob)&&ManifestationController.ownsComparison(mob)){
                p.sendSystemMessage(Component.literal("Preview: "+clip+" | /wtydark stop para remover."));return true;
            }
            mob.discard();return false;
        }
        p.sendSystemMessage(Component.literal("Use uma área plana e aberta para visualizar."));return false;
    }
    static boolean spawn(ServerPlayer p){
        if(!PursuerV9Assets.available()){
            p.sendSystemMessage(Component.literal("Instale os assets V9.7 antes de comparar."));
            return false;
        }
        if(!ManifestationController.free()||BlackoutEvents.eventActive()){
            p.sendSystemMessage(Component.literal("Use /wtydark stop antes de comparar."));
            return false;
        }
        var level=p.serverLevel();
        float yaw=p.getYRot();
        double angle=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(angle),0,Math.cos(angle));
        Vec3 right=new Vec3(-forward.z,0,forward.x);
        for(int distance:new int[]{5,7,9})for(int dy:new int[]{0,1,-1,2,-2}){
            Vec3 center=p.position().add(forward.scale(distance)).add(0,dy,0);
            BlockPos left=BlockPos.containing(center.subtract(right.scale(2)));
            BlockPos rightPos=BlockPos.containing(center.add(right.scale(2)));
            if(!level.hasChunkAt(left)||!level.hasChunkAt(rightPos))continue;
            if(!level.getBlockState(left.below()).isSolidRender(level,left.below())
                    ||!level.getBlockState(rightPos.below()).isSolidRender(level,rightPos.below()))continue;
            var a=EncounterEntities.LISTENER.create(level);
            var b=EncounterEntities.LISTENER.create(level);
            if(a==null||b==null){if(a!=null)a.discard();if(b!=null)b.discard();return false;}
            a.moveTo(left.getX()+0.5,left.getY(),left.getZ()+0.5,yaw+180,0);
            b.moveTo(rightPos.getX()+0.5,rightPos.getY(),rightPos.getZ()+0.5,yaw+180,0);
            a.prepareComparison(false,yaw+180);b.prepareComparison(true,yaw+180);
            if(!level.noCollision(a)||!level.noCollision(b)||level.containsAnyLiquid(a.getBoundingBox())
                    ||level.containsAnyLiquid(b.getBoundingBox())||a.getBoundingBox().intersects(b.getBoundingBox())
                    ||a.getBoundingBox().intersects(p.getBoundingBox())||b.getBoundingBox().intersects(p.getBoundingBox())){
                a.discard();b.discard();continue;
            }
            if(level.addFreshEntity(a)&&ManifestationController.ownsComparison(a)
                    &&level.addFreshEntity(b)&&ManifestationController.ownsComparison(b)){
                p.sendSystemMessage(Component.literal("Original à esquerda | V9.7 à direita. /wtydark stop para remover."));
                return true;
            }
            a.discard();b.discard();return false;
        }
        p.sendSystemMessage(Component.literal("Sem espaço para os dois modelos. Tente em terreno plano e aberto."));
        return false;
    }
}
