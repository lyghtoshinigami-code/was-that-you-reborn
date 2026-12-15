package wasthatyou.lab.smartnpc.mixin;
import wasthatyou.lab.smartnpc.PersonaLab;
import com.pla.smart_npc.entity.PlayerNpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide the body, held items, armor, name and dispatcher shadow during the Other's cloak. */
@Mixin(EntityRenderDispatcher.class)
public abstract class OtherRenderMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void wty$hideOther(E entity, double x, double y, double z,
            float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci) {
        if (entity instanceof PlayerNpcEntity npc && "other".equals(PersonaLab.role(npc))
                && npc.hasEffect(MobEffects.INVISIBILITY)) ci.cancel();
    }
}
