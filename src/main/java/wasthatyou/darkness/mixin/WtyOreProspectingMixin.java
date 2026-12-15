package wasthatyou.darkness.mixin;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.AbstractDoToClosestObjectTask;
import com.player2.playerengine.tasks.resources.MineAndCollectTask;
import com.player2.playerengine.tasks.base.Task;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.OtherPresenceEntity;
import wasthatyou.darkness.events.PresenceProspectTask;
@Mixin(value=AbstractDoToClosestObjectTask.class,remap=false)
public abstract class WtyOreProspectingMixin {
    @Inject(method="getWanderTask",at=@At("HEAD"),cancellable=true)
    private void wty$prospect(PlayerEngineController mod,CallbackInfoReturnable<Task> cir){
        if(mod.getEntity() instanceof OtherPresenceEntity && (Object)this instanceof MineAndCollectTask.MineOrCollectTask){
            var blocks=((WtyMineOrCollectAccessor)(Object)this).wty$blocks();
            if(PresenceProspectTask.supports(blocks))cir.setReturnValue(new PresenceProspectTask(blocks));
        }
    }
}
