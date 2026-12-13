package wasthatyou.mind.tools;

import java.util.Objects;
import java.util.Optional;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Stimulus;

/** Structural validation only. A valid request does not imply that a tool is available. */
public record ActionRequest(Version version, long sequence, Intent intent, int manifestRevision,
                            Window window, Arguments arguments) {
    public ActionRequest {
        Objects.requireNonNull(version);
        Objects.requireNonNull(intent);
        Objects.requireNonNull(window);
        Objects.requireNonNull(arguments);
        if (sequence <= 0 || manifestRevision <= 0) throw new IllegalArgumentException("Invalid request id or revision");
        if (!intent.candidate().parameters.isInstance(arguments))
            throw new IllegalArgumentException("Wrong parameter schema");
        if (!intent.trigger().validity().contains(window.start()) || window.end() > intent.deadline())
            throw new IllegalArgumentException("Request outlives intent");
        var budget = intent.candidate().cost();
        if (budget.maxTicks() > 0 && window.duration() > budget.maxTicks())
            throw new IllegalArgumentException("Capability deadline exceeded");
        if (arguments instanceof Arguments.Investigate investigation) {
            var sample = investigation.sample();
            if (intent.trigger().kind() != Stimulus.Kind.EVIDENCE_ADMITTED
                    || sample.id() != intent.trigger().cause()
                    || intent.trigger().validity().start() < sample.acquiredAt()
                    || intent.trigger().validity().end() > sample.report().validity().end()
                    || !sample.permits(intent.context(), Observation.Purpose.INVESTIGATE, window.start())
                    || sample.report().origin().source() != Observation.Source.PURSUER_SOUND
                    || window.end() > sample.report().validity().end()
                    || window.duration() > investigation.maxTicks())
                throw new IllegalArgumentException("Invalid sample or budget");
        }
    }

    public Optional<Evidence> evidence() {
        return arguments instanceof Arguments.Investigate details ? Optional.of(details.sample()) : Optional.empty();
    }

    public Capability capability() { return intent.candidate(); }
    public Context context() { return intent.context(); }
}
