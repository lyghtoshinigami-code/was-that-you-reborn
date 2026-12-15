package wasthatyou.darkness.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.PresencePlacementInteraction;
import wasthatyou.darkness.events.PresencePlacementOrder;

/** Vanilla direction queries assume a Player, but Direction accepts any Entity. */
@Mixin(BlockPlaceContext.class)
public abstract class WtyEntityPlacementContextMixin {
    @Inject(method="getNearestLookingDirection",at=@At("HEAD"),cancellable=true)
    private void wty$nearest(CallbackInfoReturnable<Direction> cir){
        var context=(BlockPlaceContext)(Object)this;
        var actor=PresencePlacementInteraction.actorFor(context);
        if(actor!=null)cir.setReturnValue(Direction.orderedByNearest(actor)[0]);
    }
    @Inject(method="getNearestLookingVerticalDirection",at=@At("HEAD"),cancellable=true)
    private void wty$vertical(CallbackInfoReturnable<Direction> cir){
        var context=(BlockPlaceContext)(Object)this;
        var actor=PresencePlacementInteraction.actorFor(context);
        if(actor!=null)cir.setReturnValue(actor.getXRot()<0?Direction.UP:Direction.DOWN);
    }
    @Inject(method="getNearestLookingDirections",at=@At("HEAD"),cancellable=true)
    private void wty$directions(CallbackInfoReturnable<Direction[]> cir){
        var context=(BlockPlaceContext)(Object)this;
        var actor=PresencePlacementInteraction.actorFor(context);
        if(actor==null)return;
        var directions=Direction.orderedByNearest(actor);
        // Preserve the placement convention: when targeting the adjacent
        // block, prefer the support face toward the original clicked block.
        if(!context.replacingClickedOnBlock())
            directions=PresencePlacementOrder.prefer(directions,context.getClickedFace().getOpposite());
        cir.setReturnValue(directions);
    }
}
