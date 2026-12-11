package wasthatyou.darkness.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Changes actual torch emission on both logical sides. Other vanilla sources retain their levels. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class TorchLightLevelMixin {
    @Inject(method="getLightEmission",at=@At("RETURN"),cancellable=true)
    private void wty$torchLight(CallbackInfoReturnable<Integer> cir){
        if((Object)this instanceof BlockState state&&
                (state.is(Blocks.TORCH)||state.is(Blocks.WALL_TORCH)))cir.setReturnValue(10);
    }
}
