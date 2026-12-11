package wasthatyou.darkness;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.events.BlackoutLighting;

/** Server-side carried-light samples. Does not mutate blocks or trust client render values. */
public final class FunctionalDynamicLight {
    private FunctionalDynamicLight(){}
    public static int emission(ItemStack stack,boolean underwater){
        if(stack.isEmpty())return 0;
        if(stack.is(Items.TORCH))return underwater?0:wasthatyou.fragilelight.TorchMoisture.light(stack);
        if(stack.is(Items.SOUL_TORCH)||stack.is(Items.REDSTONE_TORCH))
            return underwater?0:((BlockItem)stack.getItem()).getBlock().defaultBlockState().getLightEmission();
        if(stack.is(Items.LANTERN))return 15;
        // Inventory light balance is independent of placed-block emission.
        if(stack.is(Items.CAMPFIRE)||stack.is(Items.SOUL_CAMPFIRE))return 0;
        if(stack.is(Items.GLOW_LICHEN))return 3;
        if(stack.is(Items.CRYING_OBSIDIAN))return 1;
        if(stack.is(Items.OCHRE_FROGLIGHT)||stack.is(Items.VERDANT_FROGLIGHT)||stack.is(Items.PEARLESCENT_FROGLIGHT)||stack.is(Items.SHROOMLIGHT))return 5;
        if(stack.is(Items.SEA_LANTERN))return 7;
        if(stack.is(Items.GLOWSTONE))return 13;
        if(stack.getItem() instanceof BlockItem item){
            if(item.getBlock()==Blocks.LIGHT)return 0;
            return Math.max(0,Math.min(15,item.getBlock().defaultBlockState().getLightEmission()));
        }
        return 0;
    }
    public static int dropped(ItemEntity item){
        if(!item.isAlive())return 0;
        return DynamicLightRules.droppedEmission(emission(item.getItem(),item.isInWater()));
    }
    private static int held(ServerPlayer p){
        if(!p.isAlive()||p.isSpectator())return 0;
        boolean wet=p.isUnderWater();
        return Math.max(emission(p.getMainHandItem(),wet),emission(p.getOffhandItem(),wet));
    }
    public static int blockLight(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||BlackoutLighting.masked(level.getLightEngine(),pos))return 0;
        int best=level.getBrightness(LightLayer.BLOCK,pos);
        if(best>=15)return 15;
        Vec3 sample=Vec3.atCenterOf(pos);
        for(ServerPlayer p:level.players()){
            int source=held(p);if(source<=best)continue;
            if(BlackoutLighting.masked(level.getLightEngine(),p.blockPosition())||
                    BlackoutLighting.masked(level.getLightEngine(),BlockPos.containing(p.getEyePosition())))continue;
            Vec3 origin=p.getEyePosition();
            double distance=origin.distanceTo(sample);
            boolean own=pos.equals(p.blockPosition())||pos.equals(BlockPos.containing(origin));
            int value=DynamicLightRules.contribution(source,own?0:distance,true,false);
            if(value<=best)continue;
            if(!own&&level.clip(new ClipContext(origin,sample,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS)continue;
            best=value;
        }
        // Local entity-section query: no global item scan, no loading chunks.
        if(best<12){
            for(ItemEntity item:level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(12),i->i.isAlive())){
                int source=dropped(item);if(source<=best)continue;
                if(BlackoutLighting.masked(level.getLightEngine(),item.blockPosition()))continue;
                Vec3 origin=item.position().add(0,0.15,0);
                boolean own=pos.equals(item.blockPosition());
                int value=DynamicLightRules.contribution(source,own?0:origin.distanceTo(sample),true,false);
                if(value<=best)continue;
                if(!own&&level.clip(new ClipContext(origin,sample,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,item)).getType()!=HitResult.Type.MISS)continue;
                best=value;
                if(best>=12)break;
            }
        }
        return best;
    }
}
