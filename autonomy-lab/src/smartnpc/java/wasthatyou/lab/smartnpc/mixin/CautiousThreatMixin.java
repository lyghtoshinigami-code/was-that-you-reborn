package wasthatyou.lab.smartnpc.mixin;
import wasthatyou.lab.smartnpc.PersonaLab;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import com.pla.smart_npc.entity.ai.CautiousThreatAi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CautiousThreatAi.class, remap = false)
public abstract class CautiousThreatMixin {
    @Inject(method = "isValidThreat", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wty$threat(PlayerNpcEntity npc, LivingEntity candidate, CallbackInfoReturnable<Boolean> cir) {
        if (npc == null || candidate == null || PersonaLab.role(npc).isEmpty()) return;
        if (candidate instanceof PlayerNpcEntity other && !PersonaLab.role(other).isEmpty()
                && npc.getLastHurtByMob() != candidate) {
            cir.setReturnValue(false);
        } else if (candidate instanceof ServerPlayer player && npc.getLastHurtByMob() != candidate
                && !PersonaLab.sees(npc, player)) {
            cir.setReturnValue(false);
        }
    }
}
