package wasthatyou.darkness.mixin;

import com.player2.playerengine.automaton.cache.WorldScanner;
import com.player2.playerengine.automaton.api.utils.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.OtherPresenceEntity;
import java.util.*;

@Mixin(value=WorldScanner.class,remap=false)
public abstract class WtyObservedWorldScannerMixin {
    @Inject(method="scanChunkRadius",at=@At("HEAD"),cancellable=true)
    private void wty$radius(IEntityContext ctx,BlockOptionalMetaLookup filter,int max,int yThreshold,int radius,CallbackInfoReturnable<List<BlockPos>> cir){
        if(ctx.entity() instanceof OtherPresenceEntity body)cir.setReturnValue(wty$select(body,ctx,filter,max,null,radius));
    }
    @Inject(method="scanChunk",at=@At("HEAD"),cancellable=true)
    private void wty$chunk(IEntityContext ctx,BlockOptionalMetaLookup filter,ChunkPos chunk,int max,int yThreshold,CallbackInfoReturnable<List<BlockPos>> cir){
        if(ctx.entity() instanceof OtherPresenceEntity body)cir.setReturnValue(wty$select(body,ctx,filter,max,chunk,16));
    }
    @org.spongepowered.asm.mixin.Unique
    private static List<BlockPos> wty$select(OtherPresenceEntity body,IEntityContext ctx,BlockOptionalMetaLookup filter,int max,ChunkPos chunk,int radius){
        var origin=ctx.feetPos();double r=Math.min(16,Math.max(0,radius))*16d;
        return new ArrayList<>(body.externalObservedBlocks().entrySet().stream()
            .filter(e->filter.has(e.getValue()))
            .map(Map.Entry::getKey)
            .filter(pos->chunk==null?origin.distSqr(pos)<=r*r:new ChunkPos(pos).equals(chunk))
            .sorted(Comparator.comparingDouble(origin::distSqr)).limit(Math.max(0,max)).toList());
    }
}
