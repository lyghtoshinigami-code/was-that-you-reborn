package wasthatyou.voice;

import java.util.*;
import java.util.function.Predicate;

/** Plans expression without granting playback permissions or storing audio. */
final class ExpressionManager {
    private ExpressionManager() {}
    enum Route { VOICE_ECHO, VOICE_COPY, SILENCE }
    record Decision(Route route,String intended,String realized,String reason) {}
    private static String key(String s) {
        return LanguageLexicon.normalize(s).replaceAll("[^\\p{L} ]"," ").replaceAll("\\s+"," ").strip();
    }
    private static int familiarity(String phrase,Set<String> known) {
        return (int)Arrays.stream(key(phrase).split(" ")).filter(known::contains).distinct().count();
    }
    static String chooseText(List<String> candidates,Collection<String> recent,Set<String> familiar) {
        var previous=new HashSet<String>();
        recent.forEach(s->previous.add(key(s)));
        return candidates.stream().filter(Objects::nonNull).filter(s->!s.isBlank())
                .max(Comparator.<String>comparingInt(s->previous.contains(key(s))?0:1)
                        .thenComparingInt(s->familiarity(s,familiar)))
                .orElse("");
    }
    /** Candidates must already express the SAME semantic goal; never substitute a different message. */
    static Decision plan(List<String> variants,Collection<String> recent,Set<String> familiar,
                         Predicate<String> wholeAvailable,Predicate<String> compositionAvailable) {
        String intended=chooseText(variants,recent,familiar);
        if(intended.isBlank())return new Decision(Route.SILENCE,"","","no_valid_intention");
        var ordered=new LinkedHashSet<String>();ordered.add(intended);ordered.addAll(variants);
        var previous=new HashSet<String>();recent.forEach(s->previous.add(key(s)));
        // A complete utterance is preferable to stitching if equally fresh and semantically equivalent.
        for(String line:ordered)if(line!=null&&!line.isBlank()&&!previous.contains(key(line))&&wholeAvailable.test(line))
            return new Decision(Route.VOICE_ECHO,intended,line,"complete_equivalent");
        for(String line:ordered)if(line!=null&&!line.isBlank()&&!previous.contains(key(line))&&compositionAvailable.test(line))
            return new Decision(Route.VOICE_COPY,intended,line,"complete_fragment_coverage");
        return new Decision(Route.SILENCE,intended,"","no_fresh_approved_realization");
    }
}
