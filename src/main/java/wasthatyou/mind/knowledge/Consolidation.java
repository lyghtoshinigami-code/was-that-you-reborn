package wasthatyou.mind.knowledge;

import java.util.HashSet;
import java.util.LinkedHashMap;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.knowledge.RegionalMemory.Region;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation;

/** Generation-local candidates. Only the canonical writer can supply a direct, newly inserted fact. */
final class Consolidation {
    private static final int CANDIDATES = 128;
    private final LinkedHashMap<ContextCell, Evidence> pending = new LinkedHashMap<>();
    private record ContextCell(Context context, Region region) {}
    private final RegionalMemory memory;
    private final long generationStart;
    // A correction may withdraw only its own episode's witnesses, never a restored occurrence.
    private final HashSet<Address> witnesses = new HashSet<>();
    private long lastTick = -1;

    Consolidation(RegionalMemory memory, Context.Session scope) {
        if (scope.environment() == Context.Environment.GAME) throw new IllegalArgumentException("Not a sensor");
        memory.attach(scope.identity());
        this.memory = memory;
        generationStart = memory.tick();
    }

    void advance(long now) {
        memory.advance(lastTick < 0 ? 1 : now - lastTick);
        lastTick = now;
        memory.episodes().advance(memory.tick(), now);
        while (!pending.isEmpty() && now - pending.firstEntry().getValue().report().validity().start()
                >= RegionalMemory.MAX_GAP) pending.pollFirstEntry();
    }

    private long historical(long capture) { return memory.tick() - (lastTick - capture); }

    EpisodicMemory episodes() { return memory.episodes(); }

    boolean begin(Evidence basis, Episode.Strategy strategy, Episode.Forecast prediction, Episode.Confidence confidence) {
        boolean corroborated = memory.history(memory.identity(), basis.context().dimension(), basis.report().cell(),
            Observation.Claim.SOUND_AT).isPresent();
        if (confidence != (corroborated ? Episode.Confidence.CORROBORATED : Episode.Confidence.DIRECT)) return false;
        return episodes().begin(basis, strategy, prediction, confidence);
    }

    void observe(Evidence sample) {
        memory.episodes().accept(sample);
        var report = sample.report();
        var context = sample.context();
        long at = report.validity().start();
        if (report.origin().source() != Observation.Source.PURSUER_SOUND
                || !sample.permits(context, Observation.Purpose.INVESTIGATE, lastTick)
                || sample.confidence() != Evidence.Confidence.DIRECT || historical(at) <= generationStart) return;
        var key = new ContextCell(context, new Region(context.dimension(), report.cell()));
        var previous = pending.remove(key);
        if (previous != null) {
            var earlier = previous.report();
            long start = earlier.validity().start();
            if (at - start >= RegionalMemory.QUIET_TICKS && earlier.validity().contains(lastTick)
                    && (earlier.cause() == 0 || earlier.cause() != report.cause())) {
                if (memory.confirm(key.region(), historical(start), historical(at))) {
                    witnesses.add(Address.of(earlier));
                    witnesses.add(Address.of(report));
                }
                return;
            }
        }
        // Within a burst only its latest capture can start a new quiet interval.
        if (pending.size() == CANDIDATES) pending.pollFirstEntry();
        pending.put(key, sample);
    }

    void invalidate(Address address, boolean conflict) {
        memory.episodes().invalidate(address);
        if (address.claim() != Observation.Claim.SOUND_AT || address.context().mode() != Context.Mode.ORDINARY
                || address.rule() != Knowledge.Rule.OCCURRENCE) return;
        var key = new ContextCell(address.context(), new Region(address.context().dimension(), address.cell()));
        var candidate = pending.get(key);
        if (candidate != null && candidate.report().validity().start() == address.observedAt()) pending.remove(key);
        if (witnesses.remove(address))
            memory.invalidate(key.region(), historical(address.observedAt()), conflict);
    }

    // Witness references live no longer than their working slots. Expiry is not a contradiction.
    void retire(Address address) { witnesses.remove(address); memory.episodes().retire(address); }

    void close() {
        pending.clear();
        witnesses.clear();
        memory.detach();
    }
}
