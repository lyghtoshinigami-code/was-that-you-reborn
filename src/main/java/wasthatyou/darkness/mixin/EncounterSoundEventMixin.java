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
        var source=context.sourceEntity();
        boolean step=event.equals(GameEvent.STEP);
        if(source!=null&&(source.isSpectator()||step&&source.isShiftKeyDown()))return;
        String key=event.unwrapKey().map(k->k.location().getPath()).orElse("");
        int acousticScore=wasthatyou.darkness.events.DeadSilenceHearing.gameScore(key,source!=null&&source.isSprinting());
        if(acousticScore>0)BlackoutEvents.acousticNoise((ServerLevel)(Object)this,pos,source,acousticScore);
        if(!(source instanceof ServerPlayer p))return;
        if(step||event.equals(GameEvent.BLOCK_PLACE)||event.equals(GameEvent.BLOCK_DESTROY)||
            event.equals(GameEvent.BLOCK_OPEN)||event.equals(GameEvent.BLOCK_CLOSE)||
            event.equals(GameEvent.CONTAINER_OPEN)||event.equals(GameEvent.CONTAINER_CLOSE)||
            event.equals(GameEvent.EAT)||event.equals(GameEvent.DRINK)||event.equals(GameEvent.SWIM)||event.equals(GameEvent.HIT_GROUND)){
            BlackoutEvents.hear((ServerLevel)(Object)this,pos,wasthatyou.darkness.events.PursuerHuntRules.hearingRange(step,p.isSprinting()),p);
        }
    }
}
