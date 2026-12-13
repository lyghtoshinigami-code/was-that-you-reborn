package wasthatyou.mind.reasoning;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.knowledge.Knowledge.Entry;
import wasthatyou.mind.knowledge.Knowledge.Kind;
import wasthatyou.mind.knowledge.Memory;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.perception.Stimulus;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Intent;

/** Pure interpretation of one scoped revision. No tools, location queries or inferred targets. */
public final class Reasoner {
    public static final int MAX_SIGNALS = 7; // The eighth alternative is always waiting.

    public record Candidate(Intent intent, Evidence premise) {}
    public record Situation(Context context, long revision, long tick, List<Candidate> candidates,
                            int insufficient, int alreadyTried, int deferred) {
        public Situation { candidates = List.copyOf(candidates); }
    }

    private static final Comparator<Entry> RECENT = Comparator
        .comparingLong((Entry e) -> e.address().observedAt()).reversed()
        .thenComparingLong(e -> e.evidence().orElseThrow().id());

    public Situation examine(Memory.Revision view, Set<Long> attempted, boolean continuing) {
        int limit = continuing ? MAX_SIGNALS - 1 : MAX_SIGNALS;
        var eligible = new ArrayList<Entry>(MAX_SIGNALS + 1);
        int insufficient = 0;
        int tried = 0;
        int deferred = 0;
        for (var entry : view.entries().values()) {
            var direct = entry.evidence().orElse(null);
            if (entry.kind() != Kind.FACT || direct == null || direct.confidence() != Evidence.Confidence.DIRECT
                    || direct.report().origin().source() != Source.PURSUER_SOUND
                    || !direct.permits(view.context(), Purpose.INVESTIGATE, view.tick())
                    || !entry.validity().contains(view.tick())) {
                insufficient++;
                continue;
            }
            if (attempted.contains(direct.id())) {
                tried++;
                continue;
            }
            int at = 0;
            while (at < eligible.size() && RECENT.compare(eligible.get(at), entry) <= 0) at++;
            eligible.add(at, entry);
            if (eligible.size() > limit) {
                eligible.removeLast();
                deferred++;
            }
        }
        var candidates = new ArrayList<Candidate>();
        for (var fact : eligible) {
            var sample = fact.evidence().orElseThrow();
            var tool = Capability.INVESTIGATE_SAMPLE;
            var goal = new Intent.Goal(sample.id(), tool.effect);
            var intent = new Intent(Version.V1, sample.id(), Stimulus.admitted(sample), view.revision(),
                goal, tool, fact.validity().end());
            candidates.add(new Candidate(intent, sample));
        }
        return new Situation(view.context(), view.revision(), view.tick(), candidates, insufficient, tried, deferred);
    }
}
