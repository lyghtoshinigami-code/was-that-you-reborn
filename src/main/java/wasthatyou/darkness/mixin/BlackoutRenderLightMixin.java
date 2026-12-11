package wasthatyou.darkness.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.BlackoutLighting;

@Mixin(value=LevelRenderer.class,priority=900)
abstract class BlackoutRenderLightMixin {
    @Inject(method="getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I",at=@At("RETURN"),cancellable=true)
    private static void wty$maskPacked(BlockAndTintGetter world,BlockPos pos,CallbackInfoReturnable<Integer> cir){
        if(BlackoutLighting.masked(world.getLightEngine(),pos))cir.setReturnValue(cir.getReturnValueI()&~0xFFFF);
    }
    @Inject(method="getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",at=@At("RETURN"),cancellable=true)
    private static void wty$maskStatePacked(BlockAndTintGetter world,BlockState state,BlockPos pos,CallbackInfoReturnable<Integer> cir){
        if(BlackoutLighting.masked(world.getLightEngine(),pos))cir.setReturnValue(cir.getReturnValueI()&~0xFFFF);
    }
}
