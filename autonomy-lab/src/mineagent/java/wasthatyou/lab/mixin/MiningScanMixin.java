package wasthatyou.lab.mixin;

import com.mineagent.engine.task.BlockScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;
import wasthatyou.lab.VisibleBlocks;

@Mixin(value = BlockScanner.ScanSession.class, remap = false)
public abstract class MiningScanMixin {
    @Shadow private ServerLevel level;
    @Shadow private int centerX;
    @Shadow private int centerY;
    @Shadow private int centerZ;
    @Inject(method = "results", at = @At("RETURN"), cancellable = true, require = 1)
    private void wty$visible(CallbackInfoReturnable<List<BlockPos>> cir) {
        var origin = new BlockPos(centerX, centerY, centerZ);
        var candidates=cir.getReturnValue();
        var visible=candidates.stream().filter(pos -> VisibleBlocks.visible(level,origin,pos)).toList();
        System.out.println("[WTY LAB] SCAN origin="+origin+" matches="+candidates.size()+" visible="+visible.size());
        cir.setReturnValue(visible);
    }
}
