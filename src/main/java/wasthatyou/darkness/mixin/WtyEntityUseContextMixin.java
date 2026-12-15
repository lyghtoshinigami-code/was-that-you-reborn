package wasthatyou.darkness.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.PresencePlacementInteraction;

/** The copied placement context loses the anonymous context's orientation. */
@Mixin(UseOnContext.class)
public abstract class WtyEntityUseContextMixin {
    @Inject(method="getHorizontalDirection",at=@At("HEAD"),cancellable=true)
    private void wty$horizontal(CallbackInfoReturnable<Direction> cir){
        var actor=PresencePlacementInteraction.actorFor((UseOnContext)(Object)this);
        if(actor!=null)cir.setReturnValue(actor.getDirection());
    }
    @Inject(method="getRotation",at=@At("HEAD"),cancellable=true)
    private void wty$rotation(CallbackInfoReturnable<Float> cir){
        var actor=PresencePlacementInteraction.actorFor((UseOnContext)(Object)this);
        if(actor!=null)cir.setReturnValue(actor.getYRot());
    }
    @Inject(method="isSecondaryUseActive",at=@At("HEAD"),cancellable=true)
    private void wty$secondary(CallbackInfoReturnable<Boolean> cir){
        var actor=PresencePlacementInteraction.actorFor((UseOnContext)(Object)this);
        if(actor!=null)cir.setReturnValue(actor.isShiftKeyDown());
    }
}
