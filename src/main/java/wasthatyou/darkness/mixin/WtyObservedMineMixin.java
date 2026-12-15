package wasthatyou.darkness.mixin;

import com.player2.playerengine.automaton.Baritone;
import com.player2.playerengine.automaton.process.MineProcess;
import com.player2.playerengine.automaton.utils.BaritoneProcessHelper;
import com.player2.playerengine.automaton.pathing.movement.CalculationContext;
import com.player2.playerengine.automaton.api.utils.BlockOptionalMetaLookup;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import wasthatyou.darkness.events.OtherPresenceEntity;
import java.util.*;

@Mixin(value=MineProcess.class,remap=false)
public abstract class WtyObservedMineMixin extends BaritoneProcessHelper {
    protected WtyObservedMineMixin(Baritone b){super(b);}
    @Shadow private BlockOptionalMetaLookup filter;
    @Shadow private List<BlockPos> knownOreLocations;
    @Shadow private List<BlockPos> blacklist;
    @Inject(method="addNearby",at=@At("HEAD"),cancellable=true)
    private void wty$nearby(CallbackInfo ci){
        if(ctx.entity() instanceof OtherPresenceEntity body){
            knownOreLocations=wty$known(body,filter,64,blacklist);
            ci.cancel();
        }
    }
    @Inject(method="searchWorld",at=@At("HEAD"),cancellable=true)
    private static void wty$search(CalculationContext ctx,BlockOptionalMetaLookup filter,int max,List<BlockPos> already,List<BlockPos> blacklist,List<BlockPos> dropped,CallbackInfoReturnable<List<BlockPos>> cir){
        if(ctx.baritone.getEntityContext().entity() instanceof OtherPresenceEntity body)
            cir.setReturnValue(wty$known(body,filter,max,blacklist));
    }
    @Unique private static List<BlockPos> wty$known(OtherPresenceEntity body,BlockOptionalMetaLookup filter,int max,List<BlockPos> blacklist){
        if(filter==null)return new ArrayList<>();
        var origin=body.blockPosition();
        return new ArrayList<>(body.externalObservedBlocks().entrySet().stream()
            .filter(e->filter.has(e.getValue())).map(Map.Entry::getKey)
            .filter(pos->!blacklist.contains(pos)).sorted(Comparator.comparingDouble(origin::distSqr))
            .limit(Math.max(0,max)).toList());
    }
}
