package wasthatyou.mind.perception;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.diagnostics.Diagnostics.Stage;
import wasthatyou.mind.domain.Context.Environment;
import wasthatyou.mind.domain.Context.Session;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Source;

/**
 * One inbox per session, shared by all dimensions, accessed by its owner thread only.
 * The composition root gives each sensor its own input, never the whole inbox.
 */
public final class ObservationInbox implements AutoCloseable {
    public static final int CAPACITY = 256;
    public static final int PER_TICK = 32;
    public static final int PER_SOURCE = 8;
    public static final int MAX_ORIGINS = 64;

    private static final Comparator<Observation> ORDER = Comparator
        .comparingLong((Observation o) -> o.validity().start())
        .thenComparing(o -> o.origin().source())
        .thenComparingLong(Observation::sequence)
        .thenComparing(o -> o.origin().context().dimension())
        .thenComparingLong(o -> o.origin().context().episode());

    public record Totals(long admitted, long rejected, Map<Code, Long> reasons, Map<Source, Long> bySource) {
        public Totals {
            reasons = Map.copyOf(reasons);
            bySource = Map.copyOf(bySource);
        }
    }

    private final EnumMap<Code, Long> reasons = new EnumMap<>(Code.class);
    private final EnumMap<Source, Long> bySource = new EnumMap<>(Source.class);
    private long admittedCount;
    private long rejectedCount;
    private final Session session;
    private final LogicalClock clock;
    private final Diagnostics diagnostics;
    private final Map<Origin, Long> sequences = new HashMap<>();
    private final EnumMap<Source, PriorityQueue<Observation>> queues = new EnumMap<>(Source.class);
    private final Source[] sources = Source.values();
    private int cursor;
    private int pending;
    private long lastTick = -1;
    private long lastDrain = -1;
    private long nextId;
    private boolean closed;

    public ObservationInbox(Session session, LogicalClock clock, Set<Origin> allowed, Diagnostics diagnostics) {
        this.session = Objects.requireNonNull(session);
        this.clock = Objects.requireNonNull(clock);
        this.diagnostics = Objects.requireNonNull(diagnostics);
        if (session.environment() == Environment.GAME && !allowed.isEmpty())
            throw new IllegalArgumentException("Game sensors disabled");
        if (allowed.size() > MAX_ORIGINS) throw new IllegalArgumentException("Too many origins");
        for (var origin : allowed) {
            if (!origin.context().session().equals(session)) throw new IllegalArgumentException("Foreign origin");
            if (session.environment() == Environment.OBSERVER && origin.source() != Source.PURSUER_SOUND)
                throw new IllegalArgumentException("Observer accepts only ordinary physical sound");
            sequences.put(origin, 0L);
        }
        for (Source source : sources) queues.put(source, new PriorityQueue<>(ORDER));
    }

    public Function<Observation, Code> input(Origin origin) {
        Objects.requireNonNull(origin);
        if (!sequences.containsKey(origin)) {
            record(now(), origin, Stage.INPUT, Code.UNBOUND, 0);
            throw new IllegalArgumentException("Unbound sensor");
        }
        return report -> offer(origin, report);
    }

    private long now() {
        if (closed) throw new IllegalStateException("Session closed");
        long tick = clock.tick();
        if (tick < 0 || tick < lastTick) throw new IllegalStateException("Invalid logical tick");
        lastTick = tick;
        return tick;
    }

    private Code offer(Origin bound, Observation report) {
        long tick = now();
        Code code;
        if (!bound.equals(report.origin())) code = Code.WRONG_SCOPE;
        else if (session.environment() == Environment.OBSERVER && report.finding() != Observation.Finding.DETECTED)
            code = Code.DENIED;
        else if (report.sequence() <= sequences.get(bound)) code = Code.DUPLICATE;
        else if (report.validity().start() > tick) code = Code.FUTURE;
        else if (!report.validity().contains(tick)) code = Code.STALE;
        else if (pending == CAPACITY) code = Code.OVERFLOW;
        else {
            queues.get(bound.source()).add(report);
            sequences.put(bound, report.sequence());
            pending++;
            code = Code.QUEUED;
        }
        record(tick, bound, Stage.INPUT, code, code == Code.WRONG_SCOPE ? 0 : report.sequence());
        return code;
    }

    private void record(long tick, Origin origin, Stage stage, Code code, long correlation) {
        if (code == Code.ADMITTED) {
            admittedCount = increment(admittedCount);
            bySource.put(origin.source(), increment(bySource.getOrDefault(origin.source(), 0L)));
        } else if (code != Code.QUEUED) {
            rejectedCount = increment(rejectedCount);
            reasons.put(code, increment(reasons.getOrDefault(code, 0L)));
        }
        diagnostics.record(tick, origin.context().mode(), stage, origin.source().ordinal(), code, correlation, pending);
    }

    private static long increment(long count) { return count == Long.MAX_VALUE ? count : count + 1; }
    public Totals totals() { return new Totals(admittedCount, rejectedCount, reasons, bySource); }

    public long rejections() { return rejectedCount; }
    public int pending() { return pending; }

    public record Batch(long tick, List<Evidence> evidence) {}

    public Session session() { return session; }
    public List<Evidence> drain() { return takeBatch().evidence(); }

    /** Select fairly before sorting the frozen batch. Expired entries also cost one inspection. */
    public Batch takeBatch() {
        long tick = now();
        if (lastDrain == tick) return new Batch(tick, List.of());
        lastDrain = tick;
        var batch = new ArrayList<Observation>(PER_TICK);
        for (int round = 0; round < PER_SOURCE && pending > 0 && batch.size() < PER_TICK; round++) {
            for (int i = 0; i < sources.length && batch.size() < PER_TICK; i++) {
                var queue = queues.get(sources[cursor]);
                cursor = (cursor + 1) % sources.length;
                var report = queue.poll();
                if (report != null) {
                    pending--;
                    batch.add(report);
                }
            }
        }
        batch.sort(ORDER);
        var admitted = new ArrayList<Evidence>(batch.size());
        for (var report : batch) {
            if (!report.validity().contains(tick)) {
                record(tick, report.origin(), Stage.ADMISSION, Code.STALE, report.sequence());
                continue;
            }
            nextId = Math.incrementExact(nextId);
            admitted.add(new Evidence(nextId, report, tick));
            record(tick, report.origin(), Stage.ADMISSION, Code.ADMITTED, nextId);
        }
        return new Batch(tick, List.copyOf(admitted));
    }

    @Override public void close() {
        closed = true;
        reasons.clear();
        bySource.clear();
        admittedCount = rejectedCount = 0;
        sequences.clear();
        queues.clear();
        pending = 0;
    }
}
