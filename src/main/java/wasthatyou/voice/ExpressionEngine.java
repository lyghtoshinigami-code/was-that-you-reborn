package wasthatyou.voice;

import com.google.gson.*;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Manual expression experiment. Text only, with fictional synthesized voice at delivery. */
final class ExpressionEngine {
    private ExpressionEngine() {}

    static JsonObject schema() {
        return JsonParser.parseString("""
                {"type":"object","additionalProperties":false,
                 "properties":{"phrase":{"type":"string","maxLength":100}},
                 "required":["phrase"]}
                """).getAsJsonObject();
    }

    static String evidence(boolean underground, String vocabulary, String previous) {
        var data = new JsonObject();
        data.addProperty("scene",underground ? "ambiente subterrâneo" : "ambiente sem detalhes confirmados");
        data.addProperty("fictional_context","teste de voz sem corpo físico");
        data.addProperty("learned_vocabulary",vocabulary == null ? "" : vocabulary);
        data.addProperty("previous",previous == null ? "" : previous);
        return data.toString();
    }

    static FreeExpression.Line parse(String raw,String previous) {
        if (raw == null || raw.length() > 1000) throw new IllegalArgumentException("bounds");
        var obj = JsonParser.parseString(raw).getAsJsonObject();
        if (!obj.keySet().equals(Set.of("phrase")) || !obj.get("phrase").isJsonPrimitive()
                || !obj.get("phrase").getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("fields");
        String phrase = obj.get("phrase").getAsString().strip().replaceAll("\\s+"," ");
        if (phrase.isBlank() || phrase.length() > 100 || phrase.split(" ").length > 12
                || !phrase.matches("\\p{L}[\\p{L} ,.!'\\-]*") || !LanguageLexicon.safeInput(phrase)
                || normalize(phrase).equals(normalize(previous)))
            throw new IllegalArgumentException("invalid phrase");
        return new FreeExpression.Line(FreeExpression.Intent.MONOLOGUE,FreeExpression.Tone.QUIET,
                phrase,FreeExpression.Topic.OWN_GOAL);
    }

    private static String normalize(String phrase) {
        return LanguageLexicon.normalize(phrase).replaceAll("[^\\p{L}]","");
    }

    static FreeExpression.Line generate(boolean underground,String vocabulary,String previous) {
        try {
            var future = LocalLanguageModel.express(evidence(underground,vocabulary,previous),schema());
            if (future == null) {
                System.out.println("[WTY EXPRESSION] CPU_BUSY");
                return null;
            }
            var raw = future.get(LocalLanguageModel.REQUEST_TIMEOUT_SECONDS + 2L,TimeUnit.SECONDS);
            if (raw == null) {
                System.out.println("[WTY EXPRESSION] MODEL_UNAVAILABLE");
                return null;
            }
            var line = parse(raw,previous);
            System.out.println("[WTY EXPRESSION] GENERATED | words=" + line.phrase().split(" ").length
                    + " | vocabulary=" + (vocabulary != null && !vocabulary.isBlank()));
            return line;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            System.out.println("[WTY EXPRESSION] REJECTED | reason=" + e.getClass().getSimpleName());
            return null;
        }
    }
}
