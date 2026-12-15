package wasthatyou.lab;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Standalone regression; run via Gradle verifyOllamaHistory. */
public final class OllamaHistoryCheck {
    public static void main(String[] args) {
        JsonObject body = JsonParser.parseString("""
            {"model":"wty-agent","messages":[
              {"role":"assistant","tool_calls":[{"id":"ollama_call_0","function":{"name":"scan_blocks","arguments":"{\\"radius\\":8}"}}]},
              {"role":"tool","tool_call_id":"ollama_call_0","content":"result"},
              {"role":"assistant","tool_calls":[{"id":"ollama_call_0","function":{"name":"look_around","arguments":{}}}]},
              {"role":"tool","tool_call_id":"ollama_call_0","content":"result"},
              {"role":"assistant","tool_calls":[{"id":"bad","function":{"name":"example","arguments":"bad json"}}]}
            ]}
            """).getAsJsonObject();
        check(OllamaHistory.normalize(body)==2,"converted count");
        var m=body.getAsJsonArray("messages");
        var f=m.get(0).getAsJsonObject().getAsJsonArray("tool_calls").get(0).getAsJsonObject().getAsJsonObject("function");
        check(f.getAsJsonObject("arguments").get("radius").getAsInt()==8,"native object");
        check(m.get(1).getAsJsonObject().get("tool_name").getAsString().equals("scan_blocks"),"first response name");
        check(m.get(3).getAsJsonObject().get("tool_name").getAsString().equals("look_around"),"reused ID");
        check(m.get(4).getAsJsonObject().getAsJsonArray("tool_calls").get(0).getAsJsonObject().getAsJsonObject("function").getAsJsonObject("arguments").has("raw"),"malformed history");
        check(OllamaHistory.normalize(body)==0,"idempotence");
        System.out.println("Ollama native history regression passed");
    }
    private static void check(boolean condition,String message) {
        if(!condition) throw new AssertionError(message);
    }
}
