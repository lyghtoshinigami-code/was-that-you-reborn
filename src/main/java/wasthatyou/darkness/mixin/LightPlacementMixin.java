package wasthatyou.darkness.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.LightPlacement;

@Mixin(BlockItem.class)
abstract class LightPlacementMixin {
    @Inject(method="placeBlock",at=@At("HEAD"))
    private void wty$beforePlacement(BlockPlaceContext context,BlockState state,CallbackInfoReturnable<Boolean> cir){
        if(context.getPlayer() instanceof ServerPlayer p)LightPlacement.begin(p,context.getClickedPos());
    }
    @Inject(method="placeBlock",at=@At("RETURN"))
    private void wty$afterPlacement(BlockPlaceContext context,BlockState state,CallbackInfoReturnable<Boolean> cir){
        if(cir.getReturnValue())wasthatyou.fragilelight.TorchMoisture.placed(context);
        if(cir.getReturnValue()&&context.getPlayer() instanceof ServerPlayer p){
            wasthatyou.darkness.events.PresenceMemory.playerPlacedWood(p.serverLevel(),context.getClickedPos());
            wasthatyou.darkness.events.AlmostHuman.recordPlayerEdit(p.serverLevel(),context.getClickedPos());
        }
        if(context.getPlayer() instanceof ServerPlayer p)LightPlacement.finish(p,cir.getReturnValue());
    }
}
