package wasthatyou.voice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalLanguageModelTest {
    @Test void requestUsesOnlyNewModelAndBoundedStructuredGeneration() {
        var schema=SemanticStudy.schema();
        var body=LocalLanguageModel.requestBody("{\"expression\":\"tá ligado\"}",schema);
        assertEquals("qwen3.5:2b",body.get("model").getAsString());
        assertFalse(body.get("stream").getAsBoolean());
        assertFalse(body.get("think").getAsBoolean());
        assertEquals(schema,body.getAsJsonObject("format"));
        assertEquals(2048,body.getAsJsonObject("options").get("num_ctx").getAsInt());
        assertEquals(96,body.getAsJsonObject("options").get("num_predict").getAsInt());
    }
}
