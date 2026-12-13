package wasthatyou.mind.foundation;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.ObservationInbox;

/** Composition boundary for one opening of a save. The caller owns the lifecycle and thread. */
public final class MindSession implements AutoCloseable {
    private final long owner = Thread.currentThread().threadId();
    private final Context.Session scope;
    private final LogicalClock clock;
    private final Diagnostics diagnostics;
    private final ObservationInbox inbox;
    private final ToolRegistry tools;
    private long lastTick = -1;
    private boolean closed;

    public MindSession(Context.Session scope, LogicalClock clock, Set<Observation.Origin> sources, boolean trace) {
        this.scope = Objects.requireNonNull(scope);
        this.clock = Objects.requireNonNull(clock);
        diagnostics = new Diagnostics(trace);
        inbox = new ObservationInbox(scope, this::now, sources, diagnostics);
        tools = new ToolRegistry(scope, this::now, diagnostics, inbox::pending);
    }

    private void checkOwner() {
        if (owner != Thread.currentThread().threadId()) throw new IllegalStateException("Foreign session thread");
    }

    private long now() {
        checkOwner();
        if (closed) throw new IllegalStateException("Session closed");
        long tick = clock.tick();
        if (tick < 0 || tick < lastTick) throw new IllegalStateException("Invalid logical clock");
        lastTick = tick;
        return tick;
    }

    public Context.Session scope() { return scope; }
    public ToolRegistry tools() { return tools; }
    public Function<Observation, Diagnostics.Code> input(Observation.Origin source) {
        checkOwner();
        return inbox.input(source);
    }
    public int pending() { checkOwner(); return inbox.pending(); }
    public List<Evidence> drain() { return inbox.drain(); }
    public Diagnostics.Snapshot diagnostics() { checkOwner(); return diagnostics.snapshot(); }

    @Override public void close() {
        checkOwner();
        closed = true;
        inbox.close();
        tools.clear();
        diagnostics.clear();
    }
}
