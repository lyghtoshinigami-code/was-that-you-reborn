package wasthatyou.mind.reasoning;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.Episode.Strategy;
import wasthatyou.mind.knowledge.Episode.Verdict;

/** A fresh projection over closed trials. No terminal receipt or physical success is implied. */
public final class Reflection {
    public enum Advice { RETAIN_SUPPORT, WEAKEN_PREDICTION, RETRACT_SUPPORT, REQUIRE_NEW_EVIDENCE }
    public record Results(int supported, int refuted, int inconclusive) {
        public int verified() { return supported + refuted; }
    }

    private Reflection() {}

    public static Advice review(Episode episode) {
        return switch (episode.verdict()) {
            case SUPPORTED -> Advice.RETAIN_SUPPORT;
            case REFUTED -> Advice.WEAKEN_PREDICTION;
            case INCONCLUSIVE -> episode.observed() == Episode.Observation.INVALIDATED
                ? Advice.RETRACT_SUPPORT : Advice.REQUIRE_NEW_EVIDENCE;
        };
    }

    public static Map<Strategy, Results> summarize(List<Episode> records) {
        var totals = new EnumMap<Strategy, Results>(Strategy.class);
        for (var item : records) {
            var strategy = item.strategy();
            var prior = totals.getOrDefault(strategy, new Results(0, 0, 0));
            Verdict result = item.verdict();
            totals.put(strategy, new Results(prior.supported() + (result == Verdict.SUPPORTED ? 1 : 0),
                prior.refuted() + (result == Verdict.REFUTED ? 1 : 0),
                prior.inconclusive() + (result == Verdict.INCONCLUSIVE ? 1 : 0)));
        }
        return java.util.Collections.unmodifiableMap(totals);
    }
}
