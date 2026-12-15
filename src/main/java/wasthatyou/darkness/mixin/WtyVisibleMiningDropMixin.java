package wasthatyou.darkness.mixin;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.resources.MineAndCollectTask;
import com.player2.playerengine.util.ItemTarget;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.darkness.events.OtherPresenceEntity;
import java.util.Optional;
@Mixin(value=MineAndCollectTask.MineOrCollectTask.class,remap=false)
public abstract class WtyVisibleMiningDropMixin {
    @Inject(method="getClosestItemDrop",at=@At("RETURN"),cancellable=true)
    private static void wty$drop(PlayerEngineController mod,Vec3 pos,ItemTarget[] items,CallbackInfoReturnable<Tuple<Double,Optional<ItemEntity>>> cir){
        if(mod.getEntity() instanceof OtherPresenceEntity body){
            var item=cir.getReturnValue().getB();
            if(item.isPresent()&&!body.externalPerceivesDrop(item.get()))cir.setReturnValue(new Tuple<>(Double.POSITIVE_INFINITY,Optional.empty()));
        }
    }
}
