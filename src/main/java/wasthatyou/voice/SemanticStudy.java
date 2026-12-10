package wasthatyou.voice;

import com.google.gson.*;
import java.util.*;

/** Model interpretations are revisable hypotheses, never new observations or proof of meaning. */
final class SemanticStudy {
    record Hypothesis(String gloss, LanguageLexicon.Purpose purpose, int observations,
                      int agreements, int revisions) {
        double confidence() {
            if (gloss.isBlank()) return 0;
            return Math.min(.85, .20 + .08 * Math.min(6, observations) + .08 * Math.min(3, agreements));
        }
        boolean meaningUsable() { return observations >= 3 && agreements >= 2 && confidence() >= .60; }
        boolean usable() { return purpose != LanguageLexicon.Purpose.OTHER && meaningUsable(); }
    }
    record Candidate(LanguageLexicon.Entry entry, Hypothesis previous, List<String> examples) {
        String evidence() {
            var data = new JsonObject();
            data.addProperty("expression", entry.expression());
            data.addProperty("kind", entry.expression().contains(" ") ? "PHRASE" : "WORD");
            data.addProperty("occurrences", entry.count());
            data.addProperty("new_occurrences", previous==null ? entry.count()
                    : Math.max(0,entry.count()-previous.observations()));
            // Heuristic intent is deliberately omitted to avoid anchoring the model.
            data.add("observed_contexts", new Gson().toJsonTree(entry.contexts()));
            data.add("short_examples", new Gson().toJsonTree(examples));
            var definitions = new JsonObject();
            var words = new LinkedHashSet<String>();
            for (String sample : examples) words.addAll(Arrays.asList(sample.split(" ")));
            words.addAll(Arrays.asList(entry.expression().split(" ")));
            for (String word : words) {
                if (definitions.size() >= 5) break;
                var base = NativeDictionary.lookup(word);
                if (base != null && Set.of(NativeDictionary.Part.NOUN,NativeDictionary.Part.VERB,
                        NativeDictionary.Part.ADJECTIVE,NativeDictionary.Part.ADVERB).contains(base.part()))
                    definitions.addProperty(word,base.meaning());
            }
            data.add("dictionary_context",definitions);
            // A revision sees evidence, not its own previous answer. This avoids
            // counting self-confirmation as independent agreement.
            return data.toString();
        }
    }
    record Answer(String gloss, LanguageLexicon.Purpose purpose) {}
    static JsonObject schema() {
        var root = new JsonObject(); root.addProperty("type","object");
        root.addProperty("additionalProperties",false);
        var fields = new JsonObject();
        var purpose = new JsonObject(); purpose.addProperty("type","string");
        var options = new JsonArray();
        for (var p : LanguageLexicon.Purpose.values()) options.add(p.name());
        purpose.add("enum",options); fields.add("purpose",purpose);
        var gloss = new JsonObject(); gloss.addProperty("type","string"); gloss.addProperty("maxLength",80);
        fields.add("meaning",gloss); root.add("properties",fields);
        var required = new JsonArray(); required.add("purpose"); required.add("meaning"); root.add("required",required);
        return root;
    }
    static boolean validGloss(String value) {
        return value != null && value.length() <= 80 && LanguageLexicon.safeInput(value)
                && value.matches("[\\p{L} ,.!?'-]*");
    }
    static Answer parse(String raw) {
        if (raw == null || raw.length() > 1000) throw new IllegalArgumentException("semantic response size");
        var obj = JsonParser.parseString(raw).getAsJsonObject();
        if (!obj.keySet().equals(Set.of("purpose","meaning"))
                || !obj.get("meaning").isJsonPrimitive() || !obj.get("meaning").getAsJsonPrimitive().isString()
                || !obj.get("purpose").isJsonPrimitive() || !obj.get("purpose").getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("semantic response fields");
        var purpose = LanguageLexicon.Purpose.valueOf(obj.get("purpose").getAsString().strip().toUpperCase(Locale.ROOT));
        String gloss = obj.get("meaning").getAsString().strip();
        if (!validGloss(gloss) || (purpose != LanguageLexicon.Purpose.OTHER && gloss.isBlank()))
            throw new IllegalArgumentException("semantic meaning bounds");
        return new Answer(gloss,purpose);
    }
    private static String canonicalGloss(String value) {
        return LanguageLexicon.normalize(value).replaceAll("[^\\p{L} ]"," ")
                .replaceAll("\\s+"," ").strip();
    }
    static Hypothesis revise(Candidate candidate, Answer answer) {
        var previous = candidate.previous();
        boolean agrees = previous != null && previous.purpose() == answer.purpose()
                && !answer.gloss().isBlank()
                && canonicalGloss(previous.gloss()).equals(canonicalGloss(answer.gloss()));
        return new Hypothesis(answer.gloss(),answer.purpose(),candidate.entry().count(),
                agrees ? Math.min(100,previous.agreements()+1) : 1,
                previous == null ? 1 : Math.min(100000,previous.revisions()+1));
    }
}
