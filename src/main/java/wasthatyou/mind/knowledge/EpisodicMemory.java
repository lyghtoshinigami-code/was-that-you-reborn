package wasthatyou.mind.knowledge;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.knowledge.Episode.*;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.perception.Observation.Source;

/** Single hypothesis per save. Active evidence and correction links never cross openings. */
public final class EpisodicMemory {
    public static final int CAPACITY = 256;
    public static final int RETENTION = 168_000;

    public record Pattern(int same, int different, int inconclusive, boolean changed, boolean revisited) {
        public int verified() { return same + different; }
    }

    public record Trial(Evidence basis, Strategy strategy, Forecast expected, Confidence confidence,
                        long started, long deadline) {}

    private final LinkedHashMap<Long, Episode> records = new LinkedHashMap<>();
    // Bounded by working slots. Removing an expired link does not refute a closed trial.
    private final HashMap<Address, Long> witnesses = new HashMap<>();
    private Trial active;
    private long floor, now, localTick;
    private boolean same, different, compromised, changed;
    private Evidence witness;

    EpisodicMemory(List<Episode> restored) {
        for (var episode : restored) records.put(episode.opened(), episode);
    }

    public List<Episode> snapshot() { return List.copyOf(records.values()); }
    public int size() { return records.size(); }
    public boolean fresh(Evidence sample) { return historical(sample) > floor; }
    public Optional<Trial> pending() { return Optional.ofNullable(active); }
    public Optional<Episode> latest() {
        return records.isEmpty() ? Optional.empty() : Optional.of(records.lastEntry().getValue());
    }

    /** Recompute from retained outcomes, so expiry, conflict and eviction undo their influence. */
    public Pattern pattern(String dimension, Cell region, Ambience ambient) {
        int sameCount = 0, differentCount = 0, unknown = 0;
        Ambience prior = null;
        for (var record : records.values()) {
            if (!record.dimension().equals(dimension) || !record.region().equals(region)) continue;
            if (record.observed() == Observation.INVALIDATED) continue;
            prior = record.ambience();
            if (!ambient.equals(prior)) continue;
            switch (record.observed()) {
                case SAME_REGION -> sameCount++;
                case DIFFERENT_REGION -> differentCount++;
                default -> unknown++;
            }
        }
        return new Pattern(sameCount, differentCount, unknown, prior != null && ambient.changedFrom(prior), prior != null);
    }

    void attach(long tick) { floor = now = tick; }

    void advance(long tick, long local) {
        now = tick;
        localTick = local;
        while (!records.isEmpty() && now - records.firstEntry().getValue().closed() >= RETENTION)
            records.pollFirstEntry();
        same = different = compromised = changed = false;
        witness = null;
        if (active != null && tick >= active.deadline()) finish(Observation.EXPIRED, active.deadline());
    }

    boolean begin(Evidence basis, Strategy strategy, Forecast forecast, Confidence confidence) {
        long capture = historical(basis);
        long deadline = Math.min(now + Episode.HORIZON, capture + Episode.SIGNAL_LIFETIME);
        if (strategy == null || confidence == null || forecast == null || confidence == Confidence.UNKNOWN
                || basis.report().validity().duration() != Episode.SIGNAL_LIFETIME
                || active != null || strategy.passive() || strategy.forecast() != forecast
                || capture <= floor || deadline - now <= Episode.MIN_GAP
                || basis.report().origin().source() != Source.PURSUER_SOUND
                || !basis.permits(basis.context(), Purpose.INVESTIGATE, localTick)) return false;
        active = new Trial(basis, strategy, forecast, confidence, now, deadline);
        return true;
    }

    private long historical(Evidence evidence) {
        return now - (localTick - evidence.report().validity().start());
    }

    void accept(Evidence followUp) {
        if (active == null || !active.basis().context().equals(followUp.context())) return;
        var report = followUp.report();
        if (report.origin().source() != Source.PURSUER_SOUND) return;
        if (report.ambience().changedFrom(active.basis().report().ambience())) {
            changed = true;
            return;
        }
        if (!report.ambience().equals(active.basis().report().ambience())) {
            compromised = true;
            return;
        }
        long cause = active.basis().report().cause();
        if (!followUp.permits(active.basis().context(), Purpose.INVESTIGATE, localTick)) {
            compromised = true;
            return;
        }
        if (historical(followUp) - active.started() < Episode.MIN_GAP
                || cause != 0 && cause == report.cause()) return;
        if (report.cell().equals(active.basis().report().cell())) same = true;
        else different = true;
        if (witness == null) witness = followUp;
    }

    void finishBatch(boolean lost) {
        // A deferred review must not revive a partial batch after the inbox drains.
        if (lost) floor = now;
        if (active == null) return;
        if (lost || compromised) finish(Observation.LOST_COVERAGE, now);
        else if (changed) finish(Observation.CONTEXT_CHANGED, now);
        else if (same && different) finish(Observation.AMBIGUOUS, now);
        else if (same || different) finish(same ? Observation.SAME_REGION : Observation.DIFFERENT_REGION, now);
    }

    private void finish(Observation outcome, long at) {
        var basis = active.basis();
        var record = new Episode(basis.context().dimension(), basis.report().cell(), basis.report().ambience(),
            historical(basis), active.started(), at, active.strategy(), active.expected(), outcome, active.confidence());
        if (records.size() == CAPACITY) records.pollFirstEntry();
        records.put(record.opened(), record);
        if (record.verdict() != Verdict.INCONCLUSIVE) {
            witnesses.put(Address.of(basis.report()), record.opened());
            witnesses.put(Address.of(witness.report()), record.opened());
        }
        floor = at;
        active = null;
    }

    void invalidate(Address address) {
        if (active != null && Address.of(active.basis().report()).equals(address))
            finish(Observation.INVALIDATED, now);
        var id = witnesses.remove(address);
        if (id != null) records.computeIfPresent(id, (ignored, record) -> record.revoked());
    }

    void retire(Address address) { witnesses.remove(address); }

    void detach() {
        active = null;
        witness = null;
        witnesses.clear();
    }
}
