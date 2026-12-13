package wasthatyou.mind.foundation;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntSupplier;
import wasthatyou.mind.diagnostics.Diagnostics;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.diagnostics.Diagnostics.Stage;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Tool;
import wasthatyou.mind.tools.ToolPort;
import wasthatyou.mind.tools.ToolPort.Manifest;
import wasthatyou.mind.tools.ToolPort.Snapshot;

/** Closed design catalog plus session-local discovery. No dispatch surface in phase one. */
public final class ToolRegistry {
    private record Binding(Manifest manifest, ToolPort port) {}

    private final Context.Session session;
    private final LogicalClock clock;
    private final Diagnostics diagnostics;
    private final IntSupplier pending;
    private final Map<Tool, Binding> bindings = new EnumMap<>(Tool.class);

    ToolRegistry(Context.Session session, LogicalClock clock, Diagnostics diagnostics, IntSupplier pending) {
        this.session = session;
        this.clock = clock;
        this.diagnostics = diagnostics;
        this.pending = pending;
    }

    /** These are descriptions, not live manifests or grants. */
    public List<Capability> catalog() { return List.of(Capability.values()); }

    public void registerSimulation(ToolPort port) {
        clock.tick(); // Also rejects stale handles after close.
        if (session.environment() != Context.Environment.SIMULATION)
            throw new IllegalStateException("Game registration disabled");
        Manifest manifest = Objects.requireNonNull(port.describe());
        for (var capability : manifest.capabilities()) {
            if (capability.resource == Capability.Resource.NO_GRANT
                    || capability.resource == Capability.Resource.CHANNEL)
                throw new IllegalArgumentException("Excluded from v1");
        }
        if (bindings.putIfAbsent(manifest.tool(), new Binding(manifest, port)) != null)
            throw new IllegalArgumentException("Duplicate tool");
    }

    public Snapshot inspect(Context context, Capability capability) {
        long now = clock.tick();
        var result = lookup(context, capability, now);
        diagnostics.record(now, context.mode(), Stage.DISCOVERY, capability.ordinal(),
            code(result.refusal()), 0, pending.getAsInt());
        return result;
    }

    private Snapshot lookup(Context context, Capability capability, long now) {
        Binding binding = bindings.get(capability.tool);
        int revision = binding == null ? 0 : binding.manifest().revision();
        Refusal reason;
        if (!session.equals(context.session())) {
            revision = 0;
            reason = Refusal.INVALID_SCOPE;
        } else if (binding == null) reason = Refusal.NOT_INTEGRATED;
        else if (!binding.manifest().capabilities().contains(capability)) reason = Refusal.UNSUPPORTED;
        else if (!capability.allowedModes().contains(context.mode())) reason = Refusal.DENIED;
        else {
            var state = binding.port().snapshot(context, capability, now);
            if (!context.equals(state.context())) reason = Refusal.INVALID_SCOPE;
            else if (state.capability() != capability) reason = Refusal.UNSUPPORTED;
            else if (state.revision() != revision) reason = Refusal.WRONG_REVISION;
            else if (state.tick() != now) reason = Refusal.STALE;
            else return state;
        }
        return new Snapshot(Version.V1, context, now, revision, capability, Optional.of(reason));
    }

    /** A successful read-only check is never a receipt, reservation or promise of execution. */
    public Optional<Refusal> validate(ActionRequest request, long currentKnowledgeRevision) {
        long now = clock.tick();
        var state = lookup(request.context(), request.capability(), now);
        var refusal = state.refusal();
        if (state.ready()) {
            if (request.manifestRevision() != state.revision()) refusal = Optional.of(Refusal.WRONG_REVISION);
            else if (!request.window().contains(now)
                    || request.intent().knowledgeRevision() != currentKnowledgeRevision)
                refusal = Optional.of(Refusal.STALE);
            else refusal = Objects.requireNonNull(bindings.get(request.capability().tool).port().validate(request, now));
        }
        diagnostics.record(now, request.context().mode(), Stage.VALIDATION, request.capability().ordinal(),
            code(refusal), session.equals(request.context().session()) ? request.sequence() : 0, pending.getAsInt());
        return refusal;
    }

    private static Code code(Optional<Refusal> refusal) {
        if (refusal.isEmpty()) return Code.READY;
        return switch (refusal.get()) {
            case NOT_INTEGRATED -> Code.UNAVAILABLE;
            case UNSUPPORTED -> Code.UNSUPPORTED;
            case INVALID_SCOPE -> Code.WRONG_SCOPE;
            case WRONG_REVISION -> Code.WRONG_REVISION;
            case STALE -> Code.STALE;
            case BUSY -> Code.BUSY;
            case CLOSING -> Code.CLOSING;
            case BUDGET -> Code.BUDGET;
            case NO_ROUTE -> Code.NO_ROUTE;
            case DENIED -> Code.DENIED;
        };
    }

    void clear() { bindings.clear(); }
}
