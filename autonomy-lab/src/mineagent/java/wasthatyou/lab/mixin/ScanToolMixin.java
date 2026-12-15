package wasthatyou.lab.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import wasthatyou.lab.VisibleBlocks;

@Mixin(targets = "com.mineagent.tools.perception.ScanBlocksTool$ScanWork", remap = false)
public abstract class ScanToolMixin {
    @Shadow private ServerLevel level;
    @Shadow private BlockPos center;
    @Shadow private int dx;
    @Shadow private int dy;
    @Shadow private int dz;
    // v1.0.1 tick(): the sole boolean local is matches. Filter before JSON AND memory.
    @ModifyVariable(method = "tick", at = @At("STORE"), ordinal = 0, require = 1)
    private boolean wty$visible(boolean matches) {
        return matches && VisibleBlocks.visible(level, center, center.offset(dx, dy, dz));
    }
}
