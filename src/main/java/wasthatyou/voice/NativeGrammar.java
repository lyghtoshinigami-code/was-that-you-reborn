package wasthatyou.voice;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Small semantic-frame grammar. Only hypothetical goals, not fabricated observations. */
final class NativeGrammar {
    enum Intent { UNDERSTAND, EXPLORE, REFLECT }
    private static String present(String lemma) {
        var word = NativeDictionary.lookup(lemma);
        if (word == null || word.part() != NativeDictionary.Part.VERB || word.firstPerson().isBlank())
            throw new IllegalArgumentException("unknown verb");
        return word.firstPerson();
    }
    static String nounPhrase(String lemma) {
        var word = NativeDictionary.lookup(lemma);
        if (word == null || word.part() != NativeDictionary.Part.NOUN)
            throw new IllegalArgumentException("unknown noun");
        return (word.gender() == NativeDictionary.Gender.F ? "esta " : "este ") + word.lemma();
    }
    static List<String> candidates(Intent intent,boolean underground) {
        var verbs = switch (intent) {
            case UNDERSTAND -> List.of("entender","compreender","conhecer");
            case EXPLORE -> List.of("explorar","examinar","observar");
            case REFLECT -> List.of("entender","conhecer","examinar");
        };
        var nouns = underground ? List.of("ambiente","lugar","região","espaço") : List.of("lugar","ambiente","região");
        var modal = List.of("querer","precisar","tentar");
        var candidates = new ArrayList<String>();
        for (String m : modal) for (String v : verbs) for (String n : nouns) {
            if (NativeDictionary.lookup(v) == null) continue;
            String object = nounPhrase(n);
            var objects = new ArrayList<String>();
            objects.add(object);
            // This modifier is available only when the game actually reports the underground context.
            if (underground) {
                var noun = NativeDictionary.lookup(n);
                objects.add(object + (noun.gender() == NativeDictionary.Gender.F ? " subterrânea" : " subterrâneo"));
            }
            for (String target : objects) {
                String base = present(m) + " " + v + " " + target;
                var phrases = new ArrayList<>(List.of(base, "ainda " + base, present(m) + " " + v + " melhor " + target));
                if (intent == Intent.REFLECT && !v.equals("examinar")) {
                    phrases.add("ainda não " + present(v) + " " + target);
                    phrases.add("não " + present(v) + " bem " + target);
                }
                for (String phrase : phrases) {
                    String line = Character.toUpperCase(phrase.charAt(0)) + phrase.substring(1) + ".";
                    if (!candidates.contains(line))
                        candidates.add(line);
                }
            }
        }
        candidates.addAll(switch (intent) {
            case UNDERSTAND -> List.of("Quero entender.","Preciso entender.","Quero saber.","Ainda não entendo.");
            case EXPLORE -> List.of("Quero observar.","Preciso explorar.","Quero ver.","Quero conhecer.");
            case REFLECT -> List.of("Ainda não sei.","Não entendi.","Preciso pensar.","Agora entendo.");
        });
        return List.copyOf(candidates);
    }
    static String compose(Intent intent,boolean underground,String previous,Set<String> familiar,Random random) {
        var candidates = candidates(intent,underground).stream()
                .filter(line -> !LanguageLexicon.normalize(line).equals(LanguageLexicon.normalize(previous))).toList();
        if (candidates.isEmpty()) return "";
        // Favor learned words without treating unrecognized words as valid grammar.
        var preferred = candidates.stream().filter(s -> Arrays.stream(LanguageLexicon.normalize(s)
                .replace(".","").split(" ")).anyMatch(familiar::contains)).toList();
        var pool = preferred.isEmpty() || random.nextInt(3) == 0 ? candidates : preferred;
        return pool.get(random.nextInt(pool.size()));
    }
    static FreeExpression.Line generate(Intent intent, boolean underground, String previous, Set<String> familiar) {
        String phrase = compose(intent,underground,previous,familiar,ThreadLocalRandom.current());
        if (phrase.isBlank()) return null;
        System.out.println("[WTY EXPRESSION] GENERATED | source=NATIVE | intent=" + intent);
        return new FreeExpression.Line(FreeExpression.Intent.MONOLOGUE,FreeExpression.Tone.QUIET,phrase,FreeExpression.Topic.OWN_GOAL);
    }
}
