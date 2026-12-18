package wasthatyou.darkness.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.client.PursuerContactAudio;

/** Keep the vanilla cache, resource reload lifecycle and per-event sample selection. */
@Mixin(SoundBufferLibrary.class)
abstract class PursuerContactBufferMixin {
    @Shadow @Final private ResourceProvider resourceManager;
    @Shadow @Final private Map<ResourceLocation,CompletableFuture<SoundBuffer>> cache;

    @Inject(method="getCompleteBuffer",at=@At("HEAD"),cancellable=true)
    private void wty$alignContact(ResourceLocation file,CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir){
        if(PursuerContactAudio.matches(file))
            cir.setReturnValue(cache.computeIfAbsent(file,id->PursuerContactAudio.load(resourceManager,id)));
    }
}
