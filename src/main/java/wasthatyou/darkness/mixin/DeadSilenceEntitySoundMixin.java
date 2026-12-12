package wasthatyou.darkness.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.events.BlackoutEvents;
import wasthatyou.darkness.events.DeadSilenceHearing;

/** Catch emitted entity sounds, including ambient mob calls that don't emit a game event. */
@Mixin(Entity.class)
abstract class DeadSilenceEntitySoundMixin {
    @Inject(method="playSound(Lnet/minecraft/sounds/SoundEvent;FF)V",at=@At("HEAD"))
    private void wty$acousticSound(SoundEvent sound,float volume,float pitch,CallbackInfo ci){
        Entity entity=(Entity)(Object)this;
        if(entity.isSilent()||entity.isSpectator()||!(entity.level() instanceof ServerLevel level))return;
        BlackoutEvents.acousticNoise(level,entity.position(),entity,DeadSilenceHearing.emittedSoundScore(volume));
    }
}
