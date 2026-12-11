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
import wasthatyou.darkness.NightVisibility;
import wasthatyou.darkness.client.EncounterClient;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Shadow @Final private NativeImage lightPixels;

    @Inject(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void wty$limitTerrainLight(float partialTick, CallbackInfo ci) {
        double strength = DarknessClient.lightingStrength();
        var level = Minecraft.getInstance().level;
        if (strength <= 0 || level == null) return;
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        int encounter=EncounterClient.visualEncounter(camera.getBlockPosition());
        for (int sky = 0; sky < 16; sky++) {
            for (int block = 0; block < 16; block++) {
                int rgba = lightPixels.getPixelRGBA(block, sky);
                double floor=DarknessClient.nightFloor(sky,level.getDayTime(),encounter);
                double cap = NightVisibility.cap(block, sky, level.getDayTime(),floor,encounter);
                int lower=(int)Math.round(255*strength*floor);
                int limit = (int)Math.round(255 * (1 - strength + strength * cap));
                int red = rgba & 255, green = (rgba >>> 8) & 255, blue = (rgba >>> 16) & 255;
                // Preserve the original hue instead of independently clipping RGB.
                int peak = Math.max(red, Math.max(green, blue));
                red=NightVisibility.channel(red,peak,lower,limit);
                green=NightVisibility.channel(green,peak,lower,limit);
                blue=NightVisibility.channel(blue,peak,lower,limit);
                lightPixels.setPixelRGBA(block, sky, (rgba & 0xff000000) | (blue << 16) | (green << 8) | red);
            }
        }
    }
}
