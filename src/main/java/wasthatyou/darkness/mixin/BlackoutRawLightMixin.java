package wasthatyou.darkness.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.BlackoutLighting;

@Mixin(LevelLightEngine.class)
abstract class BlackoutRawLightMixin {
    @Inject(method="getRawBrightness",at=@At("HEAD"),cancellable=true)
    private void wty$maskRawLight(BlockPos pos,int skyDarkening,CallbackInfoReturnable<Integer> cir){
        if(BlackoutLighting.masked(this,pos)){
            var engine=(LevelLightEngine)(Object)this;
            cir.setReturnValue(Math.max(0,engine.getLayerListener(LightLayer.SKY).getLightValue(pos)-skyDarkening));
        }
    }
}
