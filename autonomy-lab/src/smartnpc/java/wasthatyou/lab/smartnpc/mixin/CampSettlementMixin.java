package wasthatyou.lab.smartnpc.mixin;
import wasthatyou.lab.smartnpc.PersonaLab;
import wasthatyou.lab.smartnpc.ResidenceAccess;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import com.pla.smart_npc.util.PlayerNpcBaseUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerNpcBaseUtil.class, remap = false)
public abstract class CampSettlementMixin {
    private static boolean wty$locked(PlayerNpcEntity npc) {
        return npc != null && "other".equals(PersonaLab.role(npc)) && !((ResidenceAccess)npc).wty$maySettle();
    }
    @Inject(method = "hasCampBaseJobs", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wty$campJobs(PlayerNpcEntity npc, CallbackInfoReturnable<Boolean> cir) {
        if (wty$locked(npc)) cir.setReturnValue(false);
    }
    @Inject(method = "setCampBaseIfAbsent", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wty$noPermanentCamp(PlayerNpcEntity npc, ServerLevel level, BlockPos pos,
            CallbackInfoReturnable<Optional<BlockPos>> cir) {
        if (wty$locked(npc)) cir.setReturnValue(Optional.empty());
    }
}
