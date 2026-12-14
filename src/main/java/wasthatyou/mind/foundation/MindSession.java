package wasthatyou.mind.foundation;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.Optional;
import java.util.function.Function;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.Knowledge;
import wasthatyou.mind.knowledge.KnowledgeMetrics;
import wasthatyou.mind.knowledge.Memory;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.knowledge.SharedKnowledge;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability.Refusal;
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
    private final SharedKnowledge memory;
    private final boolean trace;
    private Simulation simulation;
    private long lastTick = -1;
    private boolean closed;

    public MindSession(Context.Session scope, LogicalClock clock, Set<Observation.Origin> sources, boolean trace) {
        this(scope, clock, sources, trace, Knowledge.Limits.DEFAULT);
    }

    public MindSession(Context.Session scope, LogicalClock clock, Set<Observation.Origin> sources, boolean trace,
                       Knowledge.Limits limits) {
        this(scope, clock, sources, trace, limits, ToolRegistry.DEFAULT_CAPACITY);
    }

    public MindSession(Context.Session scope, LogicalClock clock, Set<Observation.Origin> sources, boolean trace,
                       Knowledge.Limits limits, int catalogCapacity) {
        this.scope = Objects.requireNonNull(scope);
        this.clock = Objects.requireNonNull(clock);
        this.trace = trace;
        diagnostics = new Diagnostics(trace);
        inbox = new ObservationInbox(scope, this::now, sources, diagnostics);
        memory = new SharedKnowledge(this::now, inbox, limits);
        tools = new ToolRegistry(scope, this::now, diagnostics, inbox::pending, catalogCapacity);
    }

    private void checkOwner() {
        if (owner != Thread.currentThread().threadId()) throw new IllegalStateException("Foreign session thread");
    }

    private long now() {
        checkOwner();
        tools.checkIdle();
        if (closed) throw new IllegalStateException("Session closed");
        long tick = clock.tick();
        if (tick < 0 || tick < lastTick) throw new IllegalStateException("Invalid logical clock");
        lastTick = tick;
        return tick;
    }

    public void attachHistory(RegionalMemory history) {
        now();
        memory.attachHistory(history);
    }

    void markCaptureLoss() { memory.markCaptureLoss(); }
    boolean incomplete() { return memory.incomplete(); }
    public boolean startTrial(Evidence basis, Episode.Strategy strategy, Episode.Forecast prediction,
                              Episode.Confidence confidence) {
        now();
        return memory.startTrial(basis, strategy, prediction, confidence);
    }

    public Simulation simulation() {
        now();
        if (simulation == null) simulation = new Simulation(scope, this::now, memory, tools, this::validate, trace);
        return simulation;
    }

    public Context.Session scope() { return scope; }
    public ToolRegistry tools() { return tools; }
    public Function<Observation, Diagnostics.Code> input(Observation.Origin source) {
        checkOwner();
        return inbox.input(source);
    }
    public int pending() { checkOwner(); return inbox.pending(); }
    public Memory.Publisher publisher(Observation.Origin source) {
        return input(source)::apply;
    }

    public Memory.Operational reader(Context context, Observation.Purpose purpose) {
        return memory.reader(context, purpose);
    }

    public List<Evidence> drain() {
        checkOwner();
        return drain(Knowledge.Changes.empty(memory.revision()));
    }

    public List<Evidence> drain(Knowledge.Changes changes) {
        checkOwner();
        return memory.advance(changes);
    }

    public KnowledgeMetrics knowledgeMetrics() { return memory.metrics(); }

    /** Read-only preflight against the actual revision and an unwithdrawn sound sample. */
    public Optional<Refusal> validate(ActionRequest request) {
        now();
        if (!scope.equals(request.context().session())) return Optional.of(Refusal.INVALID_SCOPE);
        if (request.intent().knowledgeRevision() != memory.revision()) return Optional.of(Refusal.STALE);
        if (request.evidence().isPresent()) {
            var sample = request.evidence().get();
            var view = reader(request.context(), sample.report().origin().source().purpose).snapshot();
            var entry = view.lookup(Knowledge.Address.of(sample.report())).entry();
            if (entry.isEmpty() || request.window().end() > entry.get().validity().end()
                    || !entry.get().evidence().equals(Optional.of(sample))) return Optional.of(Refusal.STALE);
        }
        return tools.validate(request, memory.revision());
    }

    public Diagnostics.Snapshot diagnostics() { checkOwner(); return diagnostics.snapshot(); }

    @Override public void close() {
        checkOwner();
        if (closed) return;
        tools.checkIdle();
        if (simulation != null) simulation.close(lastTick);
        tools.clear();
        closed = true;
        inbox.close();
        memory.clear();
        diagnostics.clear();
    }
}
