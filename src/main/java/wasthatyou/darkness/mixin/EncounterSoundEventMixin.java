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
        if(!(context.sourceEntity() instanceof ServerPlayer p)||p.isSpectator())return;
        boolean step=event.equals(GameEvent.STEP);
        if(step&&p.isShiftKeyDown())return;
        if(step||event.equals(GameEvent.BLOCK_PLACE)||event.equals(GameEvent.BLOCK_DESTROY)||
            event.equals(GameEvent.BLOCK_OPEN)||event.equals(GameEvent.BLOCK_CLOSE)||
            event.equals(GameEvent.CONTAINER_OPEN)||event.equals(GameEvent.CONTAINER_CLOSE)||
            event.equals(GameEvent.EAT)||event.equals(GameEvent.DRINK)||event.equals(GameEvent.SWIM)||event.equals(GameEvent.HIT_GROUND)){
            int score=step?(p.isSprinting()?70:35):
                event.equals(GameEvent.HIT_GROUND)?90:
                event.equals(GameEvent.BLOCK_PLACE)||event.equals(GameEvent.BLOCK_DESTROY)?80:
                event.equals(GameEvent.SWIM)?60:55;
            BlackoutEvents.reportGameNoise(p,score);
            BlackoutEvents.hear((ServerLevel)(Object)this,pos,wasthatyou.darkness.events.PursuerHuntRules.hearingRange(step,p.isSprinting()),p);
        }
    }
}
