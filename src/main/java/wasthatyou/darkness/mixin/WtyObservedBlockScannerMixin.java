package wasthatyou.darkness.mixin;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.commands.BlockScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import wasthatyou.darkness.events.OtherPresenceEntity;
import java.util.*;

/** For the WTY body, replace both close and asynchronous full-chunk scanning. */
@Mixin(value=BlockScanner.class,remap=false)
public abstract class WtyObservedBlockScannerMixin {
    @Shadow @Final private PlayerEngineController mod;
    @Shadow @Final private HashMap<Block,HashSet<BlockPos>> trackedBlocks;
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void wty$visualCatalogue(CallbackInfo ci){
        if(!(mod.getEntity() instanceof OtherPresenceEntity body))return;
        trackedBlocks.clear();
        body.externalObservedBlocks().forEach((pos,state)->trackedBlocks.computeIfAbsent(state.getBlock(),k->new HashSet<>()).add(pos));
        ci.cancel();
    }
    @Inject(method="addBlock",at=@At("HEAD"),cancellable=true)
    private void wty$visibleEvent(Block block,BlockPos pos,CallbackInfo ci){
        if(mod.getEntity() instanceof OtherPresenceEntity body){
            // No global placement event may add another player's unseen block.
            if(body.externalObserveNearby(pos)){
                var state=body.externalObservedBlocks().get(pos);
                if(state!=null&&state.is(block))trackedBlocks.computeIfAbsent(block,k->new HashSet<>()).add(pos.immutable());
            }
            ci.cancel();
        }
    }
}
