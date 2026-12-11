package wasthatyou.darkness.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.BlackoutLighting;

@Mixin(LightEngine.class)
abstract class BlackoutLightQueryMixin {
    @Inject(method="getLightValue",at=@At("HEAD"),cancellable=true)
    private void wty$maskBlockLight(BlockPos pos,CallbackInfoReturnable<Integer> cir){
        if(BlackoutLighting.masked(this,pos))cir.setReturnValue(0);
    }
}
