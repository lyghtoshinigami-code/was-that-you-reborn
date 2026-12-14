package wasthatyou.mind.tools;

import java.util.List;
import java.util.Set;
import wasthatyou.mind.domain.Context;

/** Alternative presentations of one identity. No per-form state or executor. */
public enum Manifestation {
    PURSUER(Limit.LOCAL_BODY, Capability.INVESTIGATE_SAMPLE),
    OTHER_PRESENCE(Limit.LOCAL_BODY, Capability.OBSERVE_SECTOR),
    ABSTRACT(Limit.NO_CONTRACT),
    ENVIRONMENT(Limit.LEGACY_SCHEDULE, Capability.REVIEW_TRANSITION, Capability.BLACKOUT_WINDOW,
        Capability.SILENCE_WINDOW),
    ABSENT(Limit.INTERNAL_ONLY);

    public enum Limit { LOCAL_BODY, LEGACY_SCHEDULE, NO_CONTRACT, INTERNAL_ONLY }
    public record Availability(Identifier capability, boolean available, Set<Capability.Constraint> requirements) {
        public Availability { requirements = Set.copyOf(requirements); }
    }

    public final Limit limit;
    private final List<Capability> capabilities;

    Manifestation(Limit limit, Capability... capabilities) {
        this.limit = limit;
        this.capabilities = List.of(capabilities);
    }

    public List<Availability> describe(Context focus, ToolKnowledge catalog) {
        return capabilities.stream().map(c -> new Availability(c.key,
            catalog.find(c.key).filter(known -> known == c).isPresent()
            && catalog.inspect(focus, c).ready(), c.constraints)).toList();
    }
}
