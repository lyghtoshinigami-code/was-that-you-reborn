package wasthatyou.mind.evolution;

import java.util.Optional;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.tools.Capability;

/** Reserved for a future history backed by verified outcomes. Synthetic reports cannot populate it. */
public interface ExperienceHistory {
    Version version();
    Context context();
    long revision();
    Optional<Experience.Episode> episode(long requestId, Capability capability);
    Optional<Experience.Reflection> reflection(long hypothesisId);
}
