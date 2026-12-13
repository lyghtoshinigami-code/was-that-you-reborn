package wasthatyou.mind.evolution;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Intent;

/**
 * Read ports for one canonical revision. Absence means unknown. No storage,
 * scoring policy, personality updates or decision authority is supplied here.
 */
public interface KnowledgeViews {
    Version version();
    Context context();
    long revision();

    Optional<Experience.Episode> episode(long requestId, Capability capability);
    Optional<Experience.Hypothesis> hypothesis(long id);
    Optional<Experience.Reflection> reflection(long hypothesisId);
    Optional<SpatialObservation> lastObservation(Cell cell);
    Optional<Competence> competence(Capability capability, int manifestRevision);
    Optional<BehaviorChange> lastChange(Intent.Goal goal);
    List<Disposition> personality();
    List<Motivation> motivations();

    /** No claim of connectivity, ownership or present navigability. */
    record SpatialObservation(Cell region, Evidence support) {
        public SpatialObservation {
            if (!support.report().cell().equals(region))
                throw new IllegalArgumentException("Wrong region");
        }
    }

    record Competence(long evaluable, long achieved, long totalTicks) {
        public Competence {
            if (evaluable <= 0 || achieved < 0 || achieved > evaluable || totalTicks < 0)
                throw new IllegalArgumentException("Invalid competence counts");
        }
    }

    record BehaviorChange(Capability previous, Capability preferred, long supportingEpisode, long tickDelta) {
        public BehaviorChange {
            if (previous == preferred || previous.effect != preferred.effect || supportingEpisode <= 0)
                throw new IllegalArgumentException("Incomparable alternatives");
        }
    }

    enum Trait { CURIOSITY, FAMILIARITY, EMPATHY, MALICE, CAUTION, AUTONOMY, CREATIVITY, PATIENCE,
                 CONFIDENCE, FRUSTRATION, IMITATION, BOREDOM }
    enum Direction { INCREASE, DECREASE }

    record Disposition(Trait trait, Direction direction, long supportingEpisode) {
        public Disposition {
            Objects.requireNonNull(trait);
            Objects.requireNonNull(direction);
            if (supportingEpisode <= 0) throw new IllegalArgumentException("Missing episode");
        }
    }

    record Motivation(Intent.Goal goal, Set<Disposition> influences, long hypothesisId) {
        public Motivation {
            Objects.requireNonNull(goal);
            if (hypothesisId <= 0 || influences.size() > 8) throw new IllegalArgumentException("Invalid motivation");
            influences = Set.copyOf(influences);
        }
    }
}
