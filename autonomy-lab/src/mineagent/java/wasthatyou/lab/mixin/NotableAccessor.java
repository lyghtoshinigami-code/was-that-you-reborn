package wasthatyou.lab.mixin;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(targets="com.mineagent.tools.perception.LookAroundTool$NotableBlock", remap=false)
public interface NotableAccessor {
    @Accessor("position") BlockPos wty$position();
}
