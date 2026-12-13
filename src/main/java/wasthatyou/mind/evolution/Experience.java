package wasthatyou.mind.evolution;

import java.util.Objects;
import java.util.Set;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation.Claim;
import wasthatyou.mind.perception.Observation.Finding;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Execution;

/**
 * Contracts for reviewing one trial. The terminal receipt and the assessment of
 * the prediction are deliberately separate. These values are not save formats.
 */
public final class Experience {
    private Experience() {}

    public enum Verdict { CONFIRMED, REFUTED, INCONCLUSIVE }
    public enum Coverage { COMPLETE, PARTIAL, NONE }

    public record Hypothesis(Version version, long id, Context context, Claim predicted,
                             Cell region, Window testWindow, Coverage minimum, Set<Evidence> basis) {
        public Hypothesis {
            Objects.requireNonNull(version);
            Objects.requireNonNull(context);
            Objects.requireNonNull(predicted);
            Objects.requireNonNull(region);
            Objects.requireNonNull(testWindow);
            Objects.requireNonNull(minimum);
            if (minimum == Coverage.NONE) throw new IllegalArgumentException("Missing coverage requirement");
            if (context.mode() == Context.Mode.DEAD_SILENCE && predicted != Claim.SOUND_AT)
                throw new IllegalArgumentException("Incompatible prediction");
            if (id <= 0 || basis.isEmpty() || basis.size() > 8)
                throw new IllegalArgumentException("Invalid hypothesis basis");
            basis = Set.copyOf(basis);
            for (var evidence : basis) {
                if (!context.equals(evidence.context()) || evidence.acquiredAt() > testWindow.start()
                        || !evidence.report().validity().contains(testWindow.start()))
                    throw new IllegalArgumentException("Foreign or late premise");
            }
        }
    }

    public record Episode(Version version, Hypothesis prediction, Set<Capability> alternatives,
                          Execution.Result result) {
        public Episode {
            Objects.requireNonNull(version);
            Objects.requireNonNull(prediction);
            if (alternatives.size() > 8) throw new IllegalArgumentException("Too many alternatives");
            alternatives = Set.copyOf(alternatives);
            var request = result.acceptance().request();
            if (alternatives.stream().anyMatch(c -> c.resource == Capability.Resource.CHANNEL
                    || c.resource == Capability.Resource.NO_GRANT || !c.allowedModes().contains(prediction.context().mode()))
                    || !request.context().equals(prediction.context())
                    || !alternatives.contains(request.capability())
                    || !prediction.testWindow().contains(result.acceptance().at()))
                throw new IllegalArgumentException("Ineligible episode");
        }
    }

    /** A terminal alone cannot confirm a prediction. Negative evidence needs full coverage. */
    public record Reflection(Version version, Episode episode, long reviewedAt, Coverage coverage, Verdict verdict,
                             Set<Evidence> followUp) {
        public Reflection {
            Objects.requireNonNull(version);
            Objects.requireNonNull(episode);
            Objects.requireNonNull(coverage);
            Objects.requireNonNull(verdict);
            if (followUp.size() > 8) throw new IllegalArgumentException("Too many observations");
            followUp = Set.copyOf(followUp);
            var prediction = episode.prediction();
            if (reviewedAt < episode.result().at()) throw new IllegalArgumentException("Missing terminal");
            if (coverage == Coverage.COMPLETE && reviewedAt < prediction.testWindow().end())
                throw new IllegalArgumentException("Observation period still open");
            for (var evidence : followUp) {
                long observed = evidence.report().validity().start();
                if (!prediction.context().equals(evidence.context()) || observed < episode.result().acceptance().at()
                        || !prediction.region().equals(evidence.report().cell()) || evidence.acquiredAt() > reviewedAt
                        || !prediction.testWindow().contains(observed)
                        || prediction.basis().stream().anyMatch(parent -> parent.id() == evidence.id()
                            || (parent.report().cause() != 0 && parent.report().cause() == evidence.report().cause()
                                && parent.report().origin().source().claim == evidence.report().origin().source().claim)))
                    throw new IllegalArgumentException("Invalid follow-up");
            }
            if (verdict == Verdict.CONFIRMED && (coverage == Coverage.NONE
                    || prediction.minimum() == Coverage.COMPLETE && coverage != Coverage.COMPLETE
                    || followUp.stream().noneMatch(e -> e.report().finding() == Finding.DETECTED
                        && e.report().origin().source().claim == prediction.predicted())))
                throw new IllegalArgumentException("Missing independent observation");
            if (verdict == Verdict.REFUTED && (coverage != Coverage.COMPLETE
                    || followUp.stream().anyMatch(e -> e.report().finding() == Finding.DETECTED
                        && e.report().origin().source().claim == prediction.predicted())))
                throw new IllegalArgumentException("Incomplete coverage");
        }
    }
}
