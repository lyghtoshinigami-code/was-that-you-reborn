package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Debug-only stationary bodies, isolated from normal encounters. */
final class PursuerComparison {
    private PursuerComparison(){}
    static boolean spawn(ServerPlayer p){
        if(!PursuerV9Assets.available()){
            p.sendSystemMessage(Component.literal("Instale os assets V9.7 antes de comparar."));
            return false;
        }
        if(!ManifestationController.free()||BlackoutEvents.eventActive()){
            p.sendSystemMessage(Component.literal("Use /wtydark stop antes de comparar."));
            return false;
        }
        boolean v10=PursuerV10Assets.available();
        var level=p.serverLevel();
        float yaw=p.getYRot();
        double angle=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(angle),0,Math.cos(angle));
        Vec3 right=new Vec3(-forward.z,0,forward.x);
        double[] offsets=v10?new double[]{-5,0,6}:new double[]{-2,2};
        for(int distance:(v10?new int[]{9,12,15}:new int[]{8,10,12}))for(int dy:new int[]{0,1,-1,2,-2}){
            Vec3 center=p.position().add(forward.scale(distance)).add(0,dy,0);
            List<BlockPos> slots=new ArrayList<>();
            for(double offset:offsets)slots.add(BlockPos.containing(center.add(right.scale(offset))));
            if(slots.stream().anyMatch(pos->!level.hasChunkAt(pos)
                    ||!level.getBlockState(pos.below()).isSolidRender(level,pos.below())))continue;
            List<ListeningEntity> bodies=new ArrayList<>();
            boolean valid=true;
            for(int i=0;i<slots.size();i++){
                var mob=EncounterEntities.LISTENER.create(level);
                if(mob==null){valid=false;break;}
                bodies.add(mob);
                var pos=slots.get(i);
                mob.moveTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,yaw+180,0);
                if(i==2)mob.prepareV10Comparison(yaw+180);
                else mob.prepareComparison(i==1,yaw+180);
                if((i==2&&!ManifestationSpace.clear(level,mob))||!level.noCollision(mob)||level.containsAnyLiquid(mob.getBoundingBox())
                        ||mob.getBoundingBox().intersects(p.getBoundingBox())){valid=false;break;}
                for(int j=0;j<i;j++)if(mob.getBoundingBox().intersects(bodies.get(j).getBoundingBox()))valid=false;
                if(!valid)break;
            }
            if(!valid){bodies.forEach(ListeningEntity::discard);continue;}
            for(var mob:bodies){
                if(!level.addFreshEntity(mob)||!ManifestationController.ownsComparison(mob)){
                    bodies.forEach(ListeningEntity::discard);return false;
                }
            }
            p.sendSystemMessage(Component.literal(v10?
                    "Original | V9.7 | V10 4.5H. /wtydark stop para remover.":
                    "Original | V9.7. Instale o pacote V10 para comparar os tres."));
            return true;
        }
        p.sendSystemMessage(Component.literal("Sem espaco para comparar. Tente em terreno plano e aberto."));
        return false;
    }
}
