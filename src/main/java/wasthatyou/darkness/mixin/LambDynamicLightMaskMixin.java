package wasthatyou.darkness.mixin;

import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.client.EncounterClient;

/** Optional hook; supports builds exposing the BlockPos luminance query. */
@Pseudo
@Mixin(targets="dev.lambdaurora.lambdynlights.LambDynLights",remap=false)
abstract class LambDynamicLightMaskMixin{
    @Inject(method={"getDynamicLightLevel(Lnet/minecraft/class_2338;)D","getDynamicLightLevel(Lnet/minecraft/core/BlockPos;)D"},at=@At("HEAD"),cancellable=true,require=0,expect=0,remap=false)
    private void wty$noDoubleLight(BlockPos pos,CallbackInfoReturnable<Double> cir){
        if(EncounterClient.masksDynamicLight(pos))cir.setReturnValue(0.0);
    }
    @Inject(method={"getDynamicLightLevel(Lnet/minecraft/class_2338;)F","getDynamicLightLevel(Lnet/minecraft/core/BlockPos;)F"},at=@At("HEAD"),cancellable=true,require=0,expect=0,remap=false)
    private void wty$noFloatLight(BlockPos pos,CallbackInfoReturnable<Float> cir){
        if(EncounterClient.masksDynamicLight(pos))cir.setReturnValue(0.0f);
    }
}
