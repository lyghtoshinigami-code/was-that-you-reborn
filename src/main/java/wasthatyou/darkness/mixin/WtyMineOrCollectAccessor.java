package wasthatyou.darkness.mixin;
import com.player2.playerengine.tasks.resources.MineAndCollectTask;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=MineAndCollectTask.MineOrCollectTask.class,remap=false)
public interface WtyMineOrCollectAccessor {
    @Accessor("blocks") Block[] wty$blocks();
}
