package wasthatyou.lab.mixin;

import com.mineagent.engine.util.McCompat;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AutoMineTool accepts #tags, but upstream McCompat.isBlock only parses IDs. */
@Mixin(value=McCompat.class, remap=false)
public abstract class BlockTagMixin {
    @Inject(method="isBlock", at=@At("HEAD"), cancellable=true, require=1)
    private static void wty$matchTag(BlockState state, String id, CallbackInfoReturnable<Boolean> cir) {
        if (id == null || !id.startsWith("#")) return;
        var key=ResourceLocation.tryParse(id.substring(1));
        cir.setReturnValue(state!=null && key!=null && state.is(TagKey.create(Registries.BLOCK,key)));
    }
}
