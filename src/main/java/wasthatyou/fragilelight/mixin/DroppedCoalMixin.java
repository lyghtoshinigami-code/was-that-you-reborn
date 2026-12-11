package wasthatyou.fragilelight.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.fragilelight.CoalMoisture;

@Mixin(ItemEntity.class)
abstract class DroppedCoalMixin {
    @Inject(method="tick",at=@At("TAIL"))
    private void wty$moisture(CallbackInfo ci){CoalMoisture.droppedTick((ItemEntity)(Object)this);}
}
