package wasthatyou.darkness.mixin;

import wasthatyou.darkness.client.DarknessClient;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.DarknessRules;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Shadow @Final private NativeImage lightPixels;

    @Inject(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void wty$limitTerrainLight(float partialTick, CallbackInfo ci) {
        double strength = DarknessClient.lightingStrength();
        var level = Minecraft.getInstance().level;
        if (strength <= 0 || level == null) return;
        for (int sky = 0; sky < 16; sky++) {
            for (int block = 0; block < 16; block++) {
                int rgba = lightPixels.getPixelRGBA(block, sky);
                double cap = DarknessRules.lightCap(block, sky, level.getDayTime());
                int limit = (int)Math.round(255 * (1 - strength + strength * cap));
                int red = rgba & 255, green = (rgba >>> 8) & 255, blue = (rgba >>> 16) & 255;
                // Preserve the original hue instead of independently clipping RGB.
                int peak = Math.max(red, Math.max(green, blue));
                if (peak > limit) {
                    red = red * limit / peak;
                    green = green * limit / peak;
                    blue = blue * limit / peak;
                }
                lightPixels.setPixelRGBA(block, sky, (rgba & 0xff000000) | (blue << 16) | (green << 8) | red);
            }
        }
    }
}
