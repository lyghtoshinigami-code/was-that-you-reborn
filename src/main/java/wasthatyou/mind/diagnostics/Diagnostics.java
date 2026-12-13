package wasthatyou.mind.diagnostics;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import wasthatyou.mind.domain.Version;

/** Session-local, single writer. No payload, coordinates, free text, UUIDs or exception messages. */
public final class Diagnostics {
    public static final int CAPACITY = 256;

    public enum Stage { INPUT, ADMISSION, DISCOVERY, VALIDATION }
    public enum Code {
        QUEUED, DUPLICATE, UNBOUND, WRONG_SCOPE, FUTURE, STALE, OVERFLOW, ADMITTED,
        UNAVAILABLE, DENIED, BUSY, READY, WRONG_REVISION, UNSUPPORTED
    }

    /** correlation is a local sensor sequence, evidence id or request number, depending on stage. */
    public record Event(Version version, long tick, Stage stage, Code code, long correlation, int pending) {
        public Event {
            Objects.requireNonNull(version);
            Objects.requireNonNull(stage);
            Objects.requireNonNull(code);
            if (tick < 0 || correlation < 0 || pending < 0) throw new IllegalArgumentException();
        }
    }

    public record Snapshot(List<Event> recent, Map<Code, Long> counts, long overwritten, int highWater) {
        public Snapshot {
            recent = List.copyOf(recent);
            counts = Map.copyOf(counts);
        }
    }

    private final boolean enabled;
    private final ArrayDeque<Event> recent = new ArrayDeque<>(CAPACITY);
    private final EnumMap<Code, Long> counts = new EnumMap<>(Code.class);
    private long overwritten;
    private int highWater;

    public Diagnostics(boolean enabled) {
        this.enabled = enabled;
    }

    private static long increment(long n) {
        return n == Long.MAX_VALUE ? n : n + 1;
    }

    public void record(long tick, Stage stage, Code code, long correlation, int pending) {
        if (!enabled) return;
        var event = new Event(Version.V1, tick, stage, code, correlation, pending);
        if (recent.size() == CAPACITY) {
            recent.removeFirst();
            overwritten = increment(overwritten);
        }
        recent.addLast(event);
        counts.put(code, increment(counts.getOrDefault(code, 0L)));
        highWater = Math.max(highWater, pending);
    }

    public Snapshot snapshot() {
        return new Snapshot(List.copyOf(recent), counts, overwritten, highWater);
    }

    public void clear() {
        recent.clear();
        counts.clear();
        highWater = 0;
        overwritten = 0;
    }
}
