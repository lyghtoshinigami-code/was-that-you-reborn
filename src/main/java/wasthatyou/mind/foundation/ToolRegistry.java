package wasthatyou.mind.foundation;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.diagnostics.Diagnostics.Stage;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Identifier;
import wasthatyou.mind.tools.Execution;
import wasthatyou.mind.tools.ToolKnowledge;
import wasthatyou.mind.tools.ToolPort;
import wasthatyou.mind.tools.ToolPort.Manifest;
import wasthatyou.mind.tools.ToolPort.Snapshot;

/** Canonical declarations per session. Adapter calls are confined to simulation and read-only preflight. */
public final class ToolRegistry implements ToolKnowledge {
    private record Binding(Manifest manifest, ToolPort port) {}
    private record Entry(Capability capability, int revision, int slot) {}

    public static final int DEFAULT_CAPACITY = 256;
    private static final int UNKNOWN = Integer.MAX_VALUE;
    private final int capacity;
    private final Context.Session session;
    private final LogicalClock clock;
    private final Diagnostics diagnostics;
    private final IntSupplier pending;
    private final Map<Identifier, Entry> known = new LinkedHashMap<>();
    private final Map<Identifier, Binding> bindings = new HashMap<>();
    private boolean inAdapter;

    ToolRegistry(Context.Session session, LogicalClock clock, Diagnostics diagnostics, IntSupplier pending, int capacity) {
        if (capacity < Capability.values().length || capacity > ToolPort.MAX_MODULE_SIZE)
            throw new IllegalArgumentException("Invalid catalog budget");
        this.capacity = capacity;
        this.session = session;
        this.clock = clock;
        this.diagnostics = diagnostics;
        this.pending = pending;
        for (var capability : Capability.values()) add(capability, 1);
    }

    void checkIdle() {
        if (inAdapter) throw new IllegalStateException("Reentrant adapter");
    }

    private long now() { return clock.tick(); }

    private void add(Capability capability, int revision) {
        var entry = new Entry(capability, revision, known.size());
        if (known.putIfAbsent(capability.key, entry) != null)
            throw new IllegalArgumentException("Duplicate capability");
    }

    /** Validate the entire module before changing the catalog. */
    public void declare(Manifest module) {
        now();
        if (known.size() + module.capabilities().size() > capacity)
            throw new IllegalArgumentException("Catalog full");
        var key = module.tool().key;
        if (bindings.containsKey(key)) throw new IllegalStateException("Manifest already bound");
        for (var entry : known.values()) {
            var owner = entry.capability().tool;
            if (owner.key.equals(key) && (owner != module.tool() || entry.revision() != module.revision()))
                throw new IllegalArgumentException("Conflicting tool identity or revision");
        }
        for (var capability : module.capabilities()) {
            if (known.containsKey(capability.key)) throw new IllegalArgumentException("Duplicate capability");
        }
        module.capabilities().stream().sorted(Comparator.comparing(c -> c.key.path()))
            .forEach(c -> add(c, module.revision()));
    }

    @Override public List<Capability> catalog() {
        now();
        return known.values().stream().map(Entry::capability).toList();
    }

    @Override public Optional<Capability> find(Identifier key) {
        now();
        return Optional.ofNullable(known.get(key)).map(Entry::capability);
    }

    private <T> T call(Supplier<T> operation) {
        checkIdle();
        inAdapter = true;
        try {
            return Objects.requireNonNull(operation.get());
        } finally {
            inAdapter = false;
        }
    }

    public void registerSimulation(ToolPort port) {
        now();
        if (session.environment() != Context.Environment.SIMULATION)
            throw new IllegalStateException("Game registration disabled");
        Manifest manifest;
        try {
            manifest = call(port::describe);
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("Adapter did not return a manifest");
        }
        for (var capability : manifest.capabilities()) {
            var entry = known.get(capability.key);
            if (entry == null || entry.capability() != capability || entry.revision() != manifest.revision())
                throw new IllegalArgumentException("Undeclared or incompatible capability");
            if (capability.resource == Capability.Resource.NO_GRANT || capability.resource == Capability.Resource.CHANNEL)
                throw new IllegalArgumentException("Excluded from v1");
        }
        if (bindings.putIfAbsent(manifest.tool().key, new Binding(manifest, port)) != null)
            throw new IllegalArgumentException("Duplicate tool");
    }

    private int slot(Capability capability) {
        var entry = known.get(capability.key);
        return entry == null || entry.capability() != capability ? UNKNOWN : entry.slot();
    }

    @Override public Snapshot inspect(Context context, Capability capability) {
        long tick = now();
        var result = lookup(context, capability, tick);
        diagnostics.record(tick, context.mode(), Stage.DISCOVERY, slot(capability),
            code(result.refusal()), 0, pending.getAsInt());
        return result;
    }

    private Snapshot lookup(Context context, Capability capability, long tick) {
        Binding binding = bindings.get(capability.tool.key);
        int revision = binding == null ? 0 : binding.manifest().revision();
        Refusal reason;
        if (!session.equals(context.session())) {
            revision = 0;
            reason = Refusal.INVALID_SCOPE;
        } else if (slot(capability) == UNKNOWN) reason = Refusal.UNSUPPORTED;
        else if (binding == null) reason = Refusal.NOT_INTEGRATED;
        else if (!binding.manifest().capabilities().contains(capability)) reason = Refusal.UNSUPPORTED;
        else if (!capability.allowedModes().contains(context.mode())) reason = Refusal.DENIED;
        else {
            try {
                var state = call(() -> binding.port().snapshot(context, capability, tick));
                if (!context.equals(state.context())) reason = Refusal.INVALID_SCOPE;
                else if (state.capability() != capability) reason = Refusal.UNSUPPORTED;
                else if (!state.version().compatibleWith(binding.manifest().version())
                        || state.revision() != revision) reason = Refusal.WRONG_REVISION;
                else if (state.tick() != tick) reason = Refusal.STALE;
                else return state;
            } catch (RuntimeException failure) {
                reason = Refusal.ADAPTER_FAILURE;
            }
        }
        return new Snapshot(Version.V1, context, tick, revision, capability, Optional.of(reason));
    }

    /** A successful check is never a receipt, reservation or promise of execution. */
    public Optional<Refusal> validate(ActionRequest request, long currentKnowledgeRevision) {
        long tick = now();
        var state = lookup(request.context(), request.capability(), tick);
        var refusal = state.refusal();
        if (state.ready()) {
            if (request.manifestRevision() != state.revision()) refusal = Optional.of(Refusal.WRONG_REVISION);
            else if (!request.window().contains(tick)
                    || request.intent().knowledgeRevision() != currentKnowledgeRevision)
                refusal = Optional.of(Refusal.STALE);
            else {
                var port = bindings.get(request.capability().tool.key).port();
                try {
                    refusal = call(() -> port.validate(request, tick));
                } catch (RuntimeException failure) {
                    refusal = Optional.of(Refusal.ADAPTER_FAILURE);
                }
            }
        }
        diagnostics.record(tick, request.context().mode(), Stage.VALIDATION, slot(request.capability()),
            code(refusal), session.equals(request.context().session()) ? request.sequence() : 0, pending.getAsInt());
        return refusal;
    }

    /** The only phase-three grant is simulated motion. No binding or executor escapes this class. */
    private ToolPort motion() {
        now();
        var capability = Capability.INVESTIGATE_SAMPLE;
        var binding = bindings.get(capability.tool.key);
        if (session.environment() != Context.Environment.SIMULATION || binding == null
                || !binding.manifest().capabilities().contains(capability))
            throw new IllegalStateException("No simulated motion binding");
        return binding.port();
    }

    Execution.Receipt submit(ActionRequest request) {
        if (request.capability() != Capability.INVESTIGATE_SAMPLE || !session.equals(request.context().session()))
            throw new IllegalArgumentException("Unauthorized operation");
        var port = motion();
        return call(() -> port.submit(request));
    }

    void cancel(Execution.Cancellation cancellation) {
        var port = motion();
        call(() -> {
            port.cancel(cancellation);
            return true;
        });
    }

    List<Execution.Result> results() {
        var port = motion();
        return call(() -> {
            var batch = port.drain();
            if (batch.size() > 8) throw new IllegalStateException("Terminal budget exceeded");
            // Read a bounded number under the guard even for a lazy, adapter-owned list.
            var copy = new java.util.ArrayList<Execution.Result>();
            for (var result : batch) {
                if (copy.size() == 8) throw new IllegalStateException("Terminal budget exceeded");
                copy.add(Objects.requireNonNull(result));
            }
            return List.copyOf(copy);
        });
    }

    private static Code code(Optional<Refusal> refusal) {
        if (refusal.isEmpty()) return Code.READY;
        return switch (refusal.get()) {
            case NOT_INTEGRATED -> Code.UNAVAILABLE;
            case INVALID_SCOPE -> Code.WRONG_SCOPE;
            case UNSUPPORTED -> Code.UNSUPPORTED;
            case WRONG_REVISION -> Code.WRONG_REVISION;
            case STALE -> Code.STALE;
            case BUSY -> Code.BUSY;
            case CLOSING -> Code.CLOSING;
            case DENIED -> Code.DENIED;
            case BUDGET -> Code.BUDGET;
            case NO_ROUTE -> Code.NO_ROUTE;
            case ADAPTER_FAILURE -> Code.ADAPTER_FAILURE;
        };
    }

    void clear() {
        checkIdle();
        bindings.clear();
        known.clear();
    }
}
