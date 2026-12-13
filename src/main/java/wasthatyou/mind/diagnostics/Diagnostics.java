package wasthatyou.mind.diagnostics;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.domain.Version;

/** Session-local, single writer. No payload, coordinates, free text, UUIDs or exception messages. */
public final class Diagnostics {
    public static final int CAPACITY = 256;

    public enum Stage { INPUT, ADMISSION, DISCOVERY, VALIDATION }
    public enum Code {
        QUEUED, DUPLICATE, UNBOUND, WRONG_SCOPE, FUTURE, STALE, OVERFLOW, ADMITTED,
        UNAVAILABLE, DENIED, BUSY, CLOSING, READY, WRONG_REVISION, UNSUPPORTED, NO_ROUTE, BUDGET, ADAPTER_FAILURE
    }

    /** Session-local slot in Source (input/admission) or Capability (discovery/validation).
     * Never a persistent identifier. The bounded key space is independent of player count. */
    public record Metric(Stage stage, int slot, Code code) {
        public Metric {
            Objects.requireNonNull(stage);
            Objects.requireNonNull(code);
            if (slot < 0 || slot >= 64) throw new IllegalArgumentException("Invalid diagnostic slot");
        }
    }

    /** correlation is a local sensor sequence, evidence id or request number, depending on stage. */
    public record Event(Version version, long tick, Mode mode, Metric metric, long correlation, int pending) {
        public Event {
            Objects.requireNonNull(version);
            Objects.requireNonNull(mode);
            Objects.requireNonNull(metric);
            if (tick < 0 || correlation < 0 || pending < 0) throw new IllegalArgumentException();
        }
    }

    public record Snapshot(List<Event> recent, Map<Code, Long> counts, Map<Metric, Long> breakdown,
                           long overwritten, int highWater) {
        public Snapshot {
            recent = List.copyOf(recent);
            counts = Map.copyOf(counts);
            breakdown = Map.copyOf(breakdown);
        }
    }

    private final boolean enabled;
    private final ArrayDeque<Event> recent = new ArrayDeque<>(CAPACITY);
    private final EnumMap<Code, Long> counts = new EnumMap<>(Code.class);
    private final Map<Metric, Long> breakdown = new HashMap<>();
    private long overwritten;
    private int highWater;

    public Diagnostics(boolean enabled) {
        this.enabled = enabled;
    }

    private static long increment(long n) {
        return n == Long.MAX_VALUE ? n : n + 1;
    }

    public void record(long tick, Mode mode, Stage stage, int slot, Code code, long correlation, int pending) {
        if (!enabled) return;
        var metric = new Metric(stage, slot, code);
        var event = new Event(Version.V1, tick, mode, metric, correlation, pending);
        if (recent.size() == CAPACITY) {
            recent.removeFirst();
            overwritten = increment(overwritten);
        }
        recent.addLast(event);
        counts.put(code, increment(counts.getOrDefault(code, 0L)));
        breakdown.put(metric, increment(breakdown.getOrDefault(metric, 0L)));
        highWater = Math.max(highWater, pending);
    }

    public Snapshot snapshot() {
        return new Snapshot(List.copyOf(recent), counts, breakdown, overwritten, highWater);
    }

    public void clear() {
        recent.clear();
        counts.clear();
        breakdown.clear();
        highWater = 0;
        overwritten = 0;
    }
}
