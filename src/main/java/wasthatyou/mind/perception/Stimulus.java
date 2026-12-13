package wasthatyou.mind.perception;

import java.util.Objects;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;

/** A reason to reevaluate, never an authorization. Revocation bypasses normal input. */
public record Stimulus(Version version, Context context, long id, Kind kind, long cause,
                       Window validity, int depth) {
    public enum Kind { EVIDENCE_ADMITTED, CONTEXT_CHANGED, MEMORY_INVALIDATED, ACTION_FINISHED }

    public Stimulus {
        Objects.requireNonNull(version);
        Objects.requireNonNull(context);
        Objects.requireNonNull(kind);
        Objects.requireNonNull(validity);
        if (id <= 0 || cause <= 0 || depth < 0 || depth > 2)
            throw new IllegalArgumentException("Invalid stimulus lineage");
    }

    public static Stimulus admitted(Evidence evidence) {
        return new Stimulus(Version.V1, evidence.context(), evidence.id(), Kind.EVIDENCE_ADMITTED,
            evidence.id(), new Window(evidence.acquiredAt(), evidence.report().validity().end()), 0);
    }
}
