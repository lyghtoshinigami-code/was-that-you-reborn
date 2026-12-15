package wasthatyou.darkness.mixin;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.player2api.Player2APIService;
import com.player2.playerengine.trackers.ChunkLoadingTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import wasthatyou.darkness.events.OtherPresenceEntity;

/** Keep WTY's local task experiment separate from the engine's network and forced chunk tickets. */
@Mixin(value=PlayerEngineController.class,remap=false)
public abstract class WtyPlayerEngineOfflineMixin {
    @Redirect(method="serverTick",at=@At(value="INVOKE",target="Lcom/player2/playerengine/player2api/Player2APIService;trySendHeartbeat()V"))
    private void wty$heartbeat(Player2APIService service){
        if(!(((PlayerEngineController)(Object)this).getEntity() instanceof OtherPresenceEntity))service.trySendHeartbeat();
    }
    @Redirect(method="serverTick",at=@At(value="INVOKE",target="Lcom/player2/playerengine/trackers/ChunkLoadingTracker;tick()Z"))
    private boolean wty$chunkTickets(ChunkLoadingTracker tracker){
        return !(((PlayerEngineController)(Object)this).getEntity() instanceof OtherPresenceEntity)&&tracker.tick();
    }
}
