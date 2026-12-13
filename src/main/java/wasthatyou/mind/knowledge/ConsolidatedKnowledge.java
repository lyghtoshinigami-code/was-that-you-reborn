package wasthatyou.mind.knowledge;

import java.util.Optional;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Observation.Claim;

/**
 * Reserved read boundary, without implementation or promotion policy. A historical
 * aggregate has no live sample, action permission, session token or player identity.
 */
public interface ConsolidatedKnowledge {
    record History(Version version, long independentEpisodes) {
        public History {
            java.util.Objects.requireNonNull(version);
            if (independentEpisodes <= 0) throw new IllegalArgumentException("Empty history");
        }
    }

    Optional<History> history(Identity save, String dimension, Cell region, Claim claim);
}
