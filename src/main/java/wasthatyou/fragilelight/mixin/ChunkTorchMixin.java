package wasthatyou.fragilelight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.fragilelight.TorchWeather;

@Mixin(LevelChunk.class)
abstract class ChunkTorchMixin {
    @Inject(method="setBlockState",at=@At("RETURN"))
    private void wty$torchChanged(BlockPos pos,BlockState state,boolean moving,CallbackInfoReturnable<BlockState> ci){
        if(ci.getReturnValue()!=null){
            LevelChunk chunk=(LevelChunk)(Object)this;
            TorchWeather.changed(chunk,pos,ci.getReturnValue(),chunk.getBlockState(pos));
        }
    }
}
