package wasthatyou.darkness.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.AtmosphereRules;
import wasthatyou.darkness.client.DarknessClient;

@Mixin(FogRenderer.class)
abstract class NightAtmosphereMixin {
    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void wty$nightFog(Camera camera, FogRenderer.FogMode mode,
            float distance, boolean thickFog, float partialTick, CallbackInfo ci) {
        double strength = DarknessClient.lightingStrength();
        var level = Minecraft.getInstance().level;
        if (strength <= 0 || level == null || mode != FogRenderer.FogMode.FOG_TERRAIN
                || camera.getFluidInCamera() != FogType.NONE || thickFog) return;
        var pos = camera.getBlockPosition();
        if (!level.hasChunkAt(pos)) return;
        int sky = level.getBrightness(LightLayer.SKY,pos);
        int block = level.getBrightness(LightLayer.BLOCK,pos);
        double density = AtmosphereRules.density(level.getDayTime(),sky,block,DarknessClient.visualExposure());
        if(wasthatyou.darkness.client.EncounterClient.visualEncounter(pos)==2){
            float end=RenderSystem.getShaderFogEnd();
            float target=(float)(end+(Math.min(end,11f)-end)*strength);
            RenderSystem.setShaderFogStart(Math.min(RenderSystem.getShaderFogStart(),target*0.18f));
            RenderSystem.setShaderFogEnd(target);return;
        }
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        // Never replace already stronger fog (e.g. vanilla status effects).
        if (end <= 24) return;
        var range = AtmosphereRules.fog(start,end,density,strength);
        if (range.end() < end) {
            RenderSystem.setShaderFogStart(range.start());
            RenderSystem.setShaderFogEnd(range.end());
        }
    }
}
