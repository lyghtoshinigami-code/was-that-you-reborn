package wasthatyou.darkness.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import wasthatyou.darkness.events.PresencePlacementInteraction;

@Mixin(ItemStack.class)
public abstract class WtyEntityItemUseMixin {
    @ModifyVariable(method="useOn",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private UseOnContext wty$actorContext(UseOnContext context){
        return PresencePlacementInteraction.safeContext(context);
    }
}
