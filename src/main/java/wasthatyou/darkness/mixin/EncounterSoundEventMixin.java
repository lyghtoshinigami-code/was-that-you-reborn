package wasthatyou.darkness.mixin;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wasthatyou.darkness.events.BlackoutEvents;

@Mixin(ServerLevel.class)
abstract class EncounterSoundEventMixin {
    @Inject(method="gameEvent",at=@At("HEAD"))
    private void wty$hear(Holder<GameEvent> event,Vec3 pos,GameEvent.Context context,CallbackInfo ci){
        if(!(context.sourceEntity() instanceof ServerPlayer p))return;
        boolean step=event==GameEvent.STEP;
        if(step&&p.isShiftKeyDown())return;
        if(step||event==GameEvent.BLOCK_PLACE||event==GameEvent.BLOCK_DESTROY||
            event==GameEvent.BLOCK_OPEN||event==GameEvent.BLOCK_CLOSE||
            event==GameEvent.CONTAINER_OPEN||event==GameEvent.CONTAINER_CLOSE||
            event==GameEvent.EAT||event==GameEvent.DRINK||event==GameEvent.SWIM||event==GameEvent.HIT_GROUND)
            BlackoutEvents.hear((ServerLevel)(Object)this,pos,step?8:12);
    }
}
