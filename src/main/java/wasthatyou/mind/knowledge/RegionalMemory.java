package wasthatyou.mind.knowledge;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Observation.Claim;

/** Durable, historical recurrence only. Nothing here implements a sensor or returns operational evidence. */
public final class RegionalMemory implements ConsolidatedKnowledge {
    public static final int CAPACITY = 512;
    public static final int RETENTION = 7 * 24_000;
    public static final int QUIET_TICKS = 40;
    public static final int MAX_GAP = 400;
    public static final int POLICY = 1;

    public enum State { CORROBORATED, DISPUTED, WITHDRAWN }

    // Policy 1 has one provenance, PURSUER_SOUND in ORDINARY, and one claim, regional recurrence.
    public record Region(String dimension, Cell cell) {
        public Region {
            cell.validateRegion(dimension);
        }
    }

    /** Minimal witness pair in save-local logical time. No reference to an emitter or active episode. */
    public record Fact(Region region, long first, long last, State state) {
        public Fact {
            Objects.requireNonNull(region);
            Objects.requireNonNull(state);
            if (first < 1 || last <= first || last - first < QUIET_TICKS || last - first >= MAX_GAP)
                throw new IllegalArgumentException("Uncorroborated record");
        }

        boolean supportedBy(long tick) { return tick == first || tick == last; }
    }

    private static final Comparator<Fact> ORDER = Comparator.comparingLong(Fact::last)
        .thenComparing(f -> f.region().dimension()).thenComparingInt(f -> f.region().cell().x())
        .thenComparingInt(f -> f.region().cell().y()).thenComparingInt(f -> f.region().cell().z());

    public record Totals(long promoted, long reinforced, long disputed, long withdrawn, long expired, long evicted) {
        public Totals {
            for (long n : new long[]{promoted, reinforced, disputed, withdrawn, expired, evicted})
                if (n < 0 || n > Long.MAX_VALUE / 8) throw new IllegalArgumentException("Invalid total");
            if (disputed + withdrawn > promoted) throw new IllegalArgumentException("Invalid losses");
        }
        public long invalidated() { return disputed + withdrawn; }
    }

    public record Snapshot(Identity identity, long tick, Totals totals, List<Fact> records, List<Episode> episodes) {
        public Snapshot(Identity identity, long tick, Totals totals, List<Fact> records) {
            this(identity, tick, totals, records, List.of());
        }

        public Snapshot {
            if (episodes.size() > EpisodicMemory.CAPACITY) throw new IllegalArgumentException("Episode limit");
            episodes = List.copyOf(episodes);
            long cursor = 0;
            for (var episode : episodes) {
                if (episode.premise() <= cursor || episode.closed() > tick
                        || tick - episode.closed() >= EpisodicMemory.RETENTION)
                    throw new IllegalArgumentException("Overlapping or stale episode");
                cursor = episode.closed();
            }
            Objects.requireNonNull(identity);
            Objects.requireNonNull(totals);
            if (tick < 0 || tick > Long.MAX_VALUE / 16 || records.size() > CAPACITY
                    || totals.promoted() + totals.reinforced() > tick * 8
                    || totals.expired() + totals.evicted() > totals.promoted())
                throw new IllegalArgumentException("Invalid historical envelope");
            records = List.copyOf(records);
            var seen = new HashSet<Region>();
            Fact previous = null;
            int active = 0;
            for (var fact : records) {
                if (fact.last() > tick || tick - fact.last() >= RETENTION || !seen.add(fact.region())
                        || previous != null && ORDER.compare(previous, fact) >= 0)
                    throw new IllegalArgumentException("Invalid historical sequence");
                if (fact.state() == State.CORROBORATED) active++;
                previous = fact;
            }
            long removed = totals.expired() + totals.evicted();
            long stillSupported = totals.promoted() - totals.invalidated();
            if (records.size() - active > totals.invalidated() || active > stillSupported
                    || stillSupported - active > removed || records.size() + removed > totals.promoted())
                throw new IllegalArgumentException("Invalid historical counts");
        }
    }

    private final Identity identity;
    private final EpisodicMemory episodes;
    private final LinkedHashMap<Region, Fact> facts = new LinkedHashMap<>();
    private final TreeSet<Fact> chronological = new TreeSet<>(ORDER);
    private long tick, promoted, reinforced, disputed, withdrawn, expired, evicted;
    private int active;
    private boolean attached;

    public RegionalMemory(Identity identity) {
        this(identity, List.of());
    }

    private RegionalMemory(Identity identity, List<Episode> restored) {
        this.identity = Objects.requireNonNull(identity);
        episodes = new EpisodicMemory(restored);
    }

    public RegionalMemory(Snapshot snapshot) {
        this(snapshot.identity(), snapshot.episodes());
        tick = snapshot.tick();
        var totals = snapshot.totals();
        promoted = totals.promoted();
        reinforced = totals.reinforced();
        disputed = totals.disputed();
        withdrawn = totals.withdrawn();
        expired = totals.expired();
        evicted = totals.evicted();
        for (var fact : snapshot.records()) put(fact);
    }

    public EpisodicMemory episodes() { return episodes; }
    public Identity identity() { return identity; }
    public long tick() { return tick; }
    public int occupied() { return facts.size(); }
    public int active() { return active; }
    public Totals totals() { return new Totals(promoted, reinforced, disputed, withdrawn, expired, evicted); }
    public Snapshot snapshot() { return new Snapshot(identity, tick, totals(), List.copyOf(chronological), episodes.snapshot()); }

    @Override public Optional<History> history(Identity save, String dimension, Cell region, Claim claim) {
        if (!identity.equals(save) || claim != Claim.SOUND_AT) return Optional.empty();
        var fact = facts.get(new Region(dimension, region));
        return fact == null || fact.state() != State.CORROBORATED
            ? Optional.empty() : Optional.of(new History(Version.V1, 2));
    }

    void attach(Identity save) {
        if (attached || !identity.equals(save)) throw new IllegalStateException("Invalid historical writer");
        attached = true;
        episodes.attach(tick);
    }

    void detach() { attached = false; episodes.detach(); }

    void advance(long delta) {
        if (delta < 1 || delta > Long.MAX_VALUE / 16 - tick) throw new IllegalArgumentException("Invalid clock");
        tick += delta;
        while (!chronological.isEmpty() && tick - chronological.first().last() >= RETENTION) {
            remove(chronological.first());
            expired++;
        }
    }

    private void remove(Fact fact) {
        chronological.remove(fact);
        facts.remove(fact.region());
        if (fact.state() == State.CORROBORATED) active--;
    }

    private void put(Fact fact) {
        chronological.add(fact);
        facts.put(fact.region(), fact);
        if (fact.state() == State.CORROBORATED) active++;
    }

    boolean confirm(Region key, long first, long last) {
        var candidate = new Fact(key, first, last, State.CORROBORATED);
        var old = facts.get(key);
        if (old != null && first <= old.last()) return false;
        if (old != null) remove(old);
        else if (facts.size() == CAPACITY) {
            remove(chronological.first());
            evicted++;
        }
        if (old != null && old.state() == State.CORROBORATED) reinforced++;
        else promoted++;
        put(candidate);
        return true;
    }

    void invalidate(Region key, long capture, boolean conflict) {
        var old = facts.get(key);
        if (old == null || !old.supportedBy(capture) || old.state() != State.CORROBORATED) return;
        remove(old);
        if (conflict) disputed++;
        else withdrawn++;
        put(new Fact(key, old.first(), old.last(), conflict ? State.DISPUTED : State.WITHDRAWN));
    }
}
