package wasthatyou.mind.knowledge;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.knowledge.Knowledge.Entry;
import wasthatyou.mind.knowledge.Knowledge.Status;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Purpose;

/** Narrow interfaces to distribute instead of granting access to a session or a writer. */
public final class Memory {
    private Memory() {}

    @FunctionalInterface public interface Publisher { Code publish(Observation observation); }
    @FunctionalInterface public interface Operational { Revision snapshot(); }
    public interface Semantic { Answer lookup(Address address); }
    public interface Spatial { List<Entry> in(Cell cell); }
    public interface Episodic {
        Context context();
        Purpose purpose();
        long revision();
        long tick();
    }

    public record Answer(Status status, Optional<Entry> entry) {
        public Answer {
            Objects.requireNonNull(status);
            if ((status == Status.KNOWN) != entry.isPresent()) throw new IllegalArgumentException("Invalid answer");
        }
    }

    /** Historical value at a single tick. Retaining it never grants current authority. */
    public static final class Revision implements Episodic, Semantic, Spatial {
        private final Context context;
        private final Purpose purpose;
        private final long revision;
        private final long tick;
        private final Map<Address, Entry> entries;
        private final Set<Address> stale;

        Revision(Context context, Purpose purpose, long revision, long tick,
                 Map<Address, Entry> entries, Set<Address> stale) {
            this.context = context;
            this.purpose = purpose;
            this.revision = revision;
            this.tick = tick;
            this.entries = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(entries));
            this.stale = Set.copyOf(stale);
        }

        public Version version() { return Version.V1; }
        @Override public Context context() { return context; }
        @Override public Purpose purpose() { return purpose; }
        @Override public long revision() { return revision; }
        @Override public long tick() { return tick; }
        public Map<Address, Entry> entries() { return entries; }

        @Override public Answer lookup(Address address) {
            var entry = Optional.ofNullable(entries.get(address));
            var status = entry.isPresent() ? Status.KNOWN : stale.contains(address) ? Status.STALE : Status.UNKNOWN;
            return new Answer(status, entry);
        }

        @Override public List<Entry> in(Cell cell) {
            return entries.values().stream().filter(entry -> entry.address().cell().equals(cell)).toList();
        }
    }
}
