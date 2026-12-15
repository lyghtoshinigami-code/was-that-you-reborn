package wasthatyou.lab.mixin;

import com.mineagent.tools.perception.LookAroundTool;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import wasthatyou.lab.VisibleBlocks;

@Mixin(value=LookAroundTool.class, remap=false)
public abstract class LookMixin {
    @Redirect(method="scanNotableBlocks", at=@At(value="INVOKE", target="Ljava/util/List;add(Ljava/lang/Object;)Z"), require=1)
    private static boolean wty$visible(List<Object> list, Object value, Level level, BlockPos origin, int radius) {
        return VisibleBlocks.visible(level, origin, ((NotableAccessor)value).wty$position()) && list.add(value);
    }
    // Do not send the upstream omniscient ore/terrain glyph map to the LLM.
    @Inject(method="localMapJson", at=@At("HEAD"), cancellable=true, require=1)
    private static void wty$hideMap(Level level, BlockPos origin, int radius, CallbackInfoReturnable<JsonObject> cir) {
        JsonObject map=new JsonObject();
        map.addProperty("orientation","unknown cells omitted; use visible blocks");
        map.addProperty("radius",0);
        JsonArray rows=new JsonArray();rows.add("@");map.add("rows",rows);
        map.addProperty("legend","@ self");
        cir.setReturnValue(map);
    }
}
