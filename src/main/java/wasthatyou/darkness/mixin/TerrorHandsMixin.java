package wasthatyou.darkness.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.TerrorCues;
import wasthatyou.darkness.client.DarknessClient;

@Mixin(ItemInHandRenderer.class)
abstract class TerrorHandsMixin {
    @Inject(method="renderHandsWithItems",at=@At("HEAD"))
    private void wty$hands(float partial,PoseStack pose,MultiBufferSource.BufferSource buffers,LocalPlayer player,int light,CallbackInfo ci){
        pose.pushPose();
        float strength=DarknessClient.tremorStrength();
        if(strength<=0)return;
        double t=player.tickCount+partial;
        pose.mulPose(Axis.ZP.rotationDegrees((float)(1.6*strength*TerrorCues.sway(t+2.3))));
        pose.translate(0,0.007*strength*TerrorCues.sway(t),0);
    }
    @Inject(method="renderHandsWithItems",at=@At("RETURN"))
    private void wty$restore(float partial,PoseStack pose,MultiBufferSource.BufferSource buffers,LocalPlayer player,int light,CallbackInfo ci){
        pose.popPose();
    }
}
