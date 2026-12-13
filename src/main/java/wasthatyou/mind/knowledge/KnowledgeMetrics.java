package wasthatyou.mind.knowledge;

import java.util.Map;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.perception.ObservationInbox;

/** Counters of actual operations. Slots and markers measure retained records, not heap bytes. */
public record KnowledgeMetrics(Version version, long revision, long tick,
                               long accepted, long duplicates, long contradictions, long expired,
                               long invalidated, long derived, long rejectedProposals, long saturation, long tooOld,
                               int live, int disputed, int occupied, int peak, int causalKeys,
                               int staleMarkers, int inspected, int proposals, Map<Source, Long> bySource,
                               ObservationInbox.Totals evidence) {
    public KnowledgeMetrics {
        bySource = Map.copyOf(bySource);
    }
}
