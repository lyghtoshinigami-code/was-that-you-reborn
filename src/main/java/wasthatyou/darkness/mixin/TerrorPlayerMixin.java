package wasthatyou.darkness.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.TerrorCues;
import wasthatyou.darkness.client.DarknessClient;

@Mixin(PlayerRenderer.class)
abstract class TerrorPlayerMixin {
    @Inject(method="setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",at=@At("TAIL"))
    private void wty$body(AbstractClientPlayer player,PoseStack pose,float age,float yaw,float partial,float scale,CallbackInfo ci){
        if(player!=Minecraft.getInstance().player || player.isSleeping())return;
        float strength=DarknessClient.tremorStrength();
        if(strength>0)pose.mulPose(Axis.ZP.rotationDegrees((float)(1.15*strength*TerrorCues.sway(player.tickCount+partial))));
    }
}
