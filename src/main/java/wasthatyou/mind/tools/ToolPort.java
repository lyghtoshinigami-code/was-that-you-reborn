package wasthatyou.mind.tools;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;

/** Executor-owned lifecycle. Only simulation bindings can participate in arbitration. */
public interface ToolPort {
    int MAX_MODULE_SIZE = 4096;

    record Manifest(Version version, Tool tool, int revision, Set<Capability> capabilities) {
        public Manifest {
            Objects.requireNonNull(version);
            Objects.requireNonNull(tool);
            if (revision <= 0 || capabilities.isEmpty() || capabilities.size() > MAX_MODULE_SIZE)
                throw new IllegalArgumentException("Invalid manifest");
            capabilities = Set.copyOf(capabilities);
            var keys = new HashSet<Identifier>();
            for (var capability : capabilities) {
                if (!keys.add(capability.key) || !version.compatibleWith(capability.version))
                    throw new IllegalArgumentException("Duplicate or incompatible capability");
                if (tool != capability.tool) throw new IllegalArgumentException("Foreign capability");
            }
        }
    }

    /** Revision zero is reserved for a missing manifest or a foreign session. */
    record Snapshot(Version version, Context context, long tick, int revision,
                    Capability capability, Optional<Capability.Refusal> refusal) {
        public Snapshot {
            Objects.requireNonNull(version);
            Objects.requireNonNull(context);
            Objects.requireNonNull(capability);
            Objects.requireNonNull(refusal);
            if (tick < 0 || revision < 0 || (revision == 0 && refusal.filter(r ->
                    r == Capability.Refusal.NOT_INTEGRATED || r == Capability.Refusal.INVALID_SCOPE
                        || r == Capability.Refusal.UNSUPPORTED).isEmpty()))
                throw new IllegalArgumentException("Invalid snapshot");
        }

        public boolean ready() { return refusal.isEmpty(); }
    }

    Manifest describe();
    Snapshot snapshot(Context context, Capability capability, long tick);
    Optional<Capability.Refusal> validate(ActionRequest request, long tick);
    Execution.Receipt submit(ActionRequest request);
    void cancel(Execution.Cancellation cancellation);
    List<Execution.Result> drain();
}
