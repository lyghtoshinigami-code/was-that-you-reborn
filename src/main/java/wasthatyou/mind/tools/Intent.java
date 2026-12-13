package wasthatyou.mind.tools;

import java.util.Objects;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Stimulus;

/** A candidate bound to one cause. Only the simulation arbiter may dispatch a planned request. */
public record Intent(Version version, long id, Stimulus trigger, long knowledgeRevision,
                     Goal goal, Capability candidate, long deadline) {
    public record Goal(long id, Capability.Effect expected) {
        public Goal {
            Objects.requireNonNull(expected);
            if (id <= 0) throw new IllegalArgumentException("Invalid goal");
        }
    }

    public Intent {
        Objects.requireNonNull(version);
        Objects.requireNonNull(trigger);
        Objects.requireNonNull(goal);
        Objects.requireNonNull(candidate);
        if (id <= 0 || knowledgeRevision < 0 || candidate.effect != goal.expected())
            throw new IllegalArgumentException("Invalid goal or candidate");
        if (deadline <= trigger.validity().start() || deadline > trigger.validity().end())
            throw new IllegalArgumentException("Intent outlives trigger");
    }

    public Context context() { return trigger.context(); }
}
