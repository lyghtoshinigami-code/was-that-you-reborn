package wasthatyou.lab.mixin;

import com.google.gson.JsonObject;
import com.mineagent.api.llm.ChatMessage;
import com.mineagent.engine.llm.OllamaNativeProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wasthatyou.lab.OllamaHistory;
import java.util.List;
import java.util.Map;

@Mixin(value = OllamaNativeProvider.class, remap = false)
public abstract class OllamaRequestMixin {
    @Inject(method = "buildRequestBody", at = @At("RETURN"), require = 1)
    private void wty$nativeArguments(String model, List<ChatMessage> messages,
            List<Map<String, Object>> tools, double temperature, int maxTokens,
            boolean stream, String cacheKey, CallbackInfoReturnable<JsonObject> cir) {
        int converted = OllamaHistory.normalize(cir.getReturnValue());
        if (converted > 0) System.out.println("[WTY LAB] Ollama native history normalized: " + converted + " calls");
    }
}
