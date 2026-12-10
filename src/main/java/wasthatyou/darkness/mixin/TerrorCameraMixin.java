package wasthatyou.darkness.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.TerrorCues;
import wasthatyou.darkness.client.DarknessClient;

@Mixin(Camera.class)
abstract class TerrorCameraMixin {
    @Shadow public abstract float getYRot();
    @Shadow public abstract float getXRot();
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Inject(method="setup",at=@At("TAIL"))
    private void wty$tremble(BlockGetter level,Entity entity,boolean detached,boolean mirror,float partial,CallbackInfo ci){
        if(entity!=Minecraft.getInstance().player)return;
        float strength=DarknessClient.tremorStrength();
        if(strength<=0)return;
        double time=entity.tickCount+partial;
        float yaw=(float)(0.78*strength*TerrorCues.sway(time));
        float pitch=(float)(0.55*strength*TerrorCues.sway(time+4.7));
        setRotation(getYRot()+yaw,Math.max(-90,Math.min(90,getXRot()+pitch)));
    }
}
