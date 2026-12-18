package wasthatyou.darkness.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.events.ListeningEntity;

@Mixin(Player.class)
abstract class GrabRiderMixin {
    @Inject(method = "rideTick", at = @At("HEAD"))
    private void wtyKeepGrabbed(CallbackInfo ci) {
        Player player = (Player)(Object)this;
        if (player.getVehicle() instanceof ListeningEntity pursuer
                && pursuer.grabScene() != 0 && pursuer.grabPlayer() == player.getId()) {
            player.setShiftKeyDown(false);
        }
    }
}
