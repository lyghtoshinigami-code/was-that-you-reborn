package wasthatyou.darkness.mixin;

import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.client.DarknessClient;

@Mixin(SoundEngine.class)
abstract class TerrorSoundMixin {
    @Shadow @Final private Map<SoundInstance,ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow private float calculateVolume(SoundInstance sound){throw new AssertionError();}
    @Unique private float wty$lastGain=1;

    @Unique private static boolean wty$world(SoundSource category){
        return category!=SoundSource.MASTER && category!=SoundSource.VOICE;
    }

    @Inject(method="calculateVolume(FLnet/minecraft/sounds/SoundSource;)F",
            at=@At("RETURN"),cancellable=true)
    private void wty$attenuate(float volume,SoundSource category,CallbackInfoReturnable<Float> cir){
        if(wty$world(category))cir.setReturnValue(cir.getReturnValueF()*DarknessClient.worldSoundGain());
    }

    @Inject(method="tickNonPaused",at=@At("TAIL"))
    private void wty$refreshPlaying(CallbackInfo ci){
        float gain=DarknessClient.worldSoundGain();
        if(Math.abs(gain-wty$lastGain)<0.008f && !(gain==1 && wty$lastGain!=1))return;
        wty$lastGain=gain;
        // Refresh existing streams as well as newly started sounds, without changing sliders.
        instanceToChannel.forEach((sound,handle)->{
            if(wty$world(sound.getSource()) && !handle.isStopped()){
                float volume=calculateVolume(sound);
                handle.execute(channel->channel.setVolume(volume));
            }
        });
    }
}
