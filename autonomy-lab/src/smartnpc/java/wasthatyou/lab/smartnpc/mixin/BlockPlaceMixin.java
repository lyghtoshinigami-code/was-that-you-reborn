package wasthatyou.lab.smartnpc.mixin;
import wasthatyou.lab.smartnpc.PersonaLab;
import wasthatyou.lab.smartnpc.PersonaMemory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.CropBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockPlaceMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void wty$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !cir.getReturnValue().consumesAction()) return;
        var pos = context.getClickedPos();
        var state = context.getLevel().getBlockState(pos);
        if (state.isAir()) return;
        PersonaLab.witnessed(player, pos, state.getBlock() instanceof CropBlock
            ? PersonaMemory.Activity.FARMING : PersonaMemory.Activity.BUILDING);
    }
}
