package wasthatyou.lab;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;

/** Convert OpenAI history into the native Ollama wire format, not model output. */
public final class OllamaHistory {
    private OllamaHistory() {}

    public static int normalize(JsonObject body) {
        if (!body.has("messages") || !body.get("messages").isJsonArray()) return 0;
        Map<String, String> names = new HashMap<>();
        int corrected = 0;
        for (JsonElement entry : body.getAsJsonArray("messages")) {
            if (!entry.isJsonObject()) continue;
            JsonObject message = entry.getAsJsonObject();
            if (message.has("tool_calls") && message.get("tool_calls").isJsonArray()) {
                // Upstream native response IDs may repeat between assistant turns.
                names.clear();
                for (JsonElement element : message.getAsJsonArray("tool_calls")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject call = element.getAsJsonObject();
                    if (!call.has("function") || !call.get("function").isJsonObject()) continue;
                    JsonObject function = call.getAsJsonObject("function");
                    if (call.has("id") && call.get("id").isJsonPrimitive()
                            && function.has("name") && function.get("name").isJsonPrimitive()) {
                        names.put(call.get("id").getAsString(), function.get("name").getAsString());
                    }
                    JsonElement args = function.get("arguments");
                    if (args != null && args.isJsonObject()) continue;
                    JsonElement parsed = args;
                    if (args != null && args.isJsonPrimitive() && args.getAsJsonPrimitive().isString()) {
                        try {
                            parsed = JsonParser.parseString(args.getAsString());
                        } catch (RuntimeException invalid) {
                            parsed = null;
                        }
                    }
                    if (parsed != null && parsed.isJsonObject()) {
                        function.add("arguments", parsed);
                    } else {
                        // Historical malformed arguments are evidence, not new actions.
                        // Keep them as an object containing the original raw value.
                        JsonObject fallback = new JsonObject();
                        if (args != null && !args.isJsonNull()) fallback.add("raw", args.deepCopy());
                        function.add("arguments", fallback);
                    }
                    corrected++;
                }
            }
            if (message.has("role") && "tool".equals(message.get("role").getAsString())
                    && message.has("tool_call_id") && message.get("tool_call_id").isJsonPrimitive()) {
                String name = names.get(message.get("tool_call_id").getAsString());
                if (name != null) message.addProperty("tool_name", name);
            }
        }
        return corrected;
    }
}
