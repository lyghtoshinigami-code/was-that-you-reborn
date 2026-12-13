package wasthatyou.mind.ports;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.perception.Observation.Claim;

/** Optional, nonblocking advice over opaque alternatives. There is no provider in the foundation. */
public interface Advisor {
    enum Kind { RANK_CANDIDATES, CHECK_CONFLICT, INTERPRET_SYMBOL }
    enum Reason { RECENT_SIGNAL, CONFLICT, RECHECK, UNKNOWN }

    /** contextToken is locally bound to session, episode, dimension and policy by the future adapter. */
    record Query(Version version, long id, long generation, long contextToken, long revision,
                 Kind kind, Set<Long> options, Set<Long> basis, Set<Claim> predicates, Window window) {
        public Query {
            Objects.requireNonNull(version);
            Objects.requireNonNull(kind);
            if (id <= 0 || generation < 0 || contextToken <= 0 || revision < 0 || window.duration() > 10)
                throw new IllegalArgumentException("Invalid advice envelope");
            if (options.isEmpty() || options.size() > 8 || basis.isEmpty() || basis.size() > 8
                    || options.stream().anyMatch(n -> n <= 0) || basis.stream().anyMatch(n -> n <= 0))
                throw new IllegalArgumentException("Invalid advice scope");
            options = Set.copyOf(options);
            basis = Set.copyOf(basis);
            predicates = Set.copyOf(predicates);
        }
    }

    record Reply(Version version, long queryId, long generation, long contextToken, long revision,
                 long option, Reason reason, Set<Long> basis) {
        public Reply {
            Objects.requireNonNull(version);
            Objects.requireNonNull(reason);
            if (queryId <= 0 || contextToken <= 0 || generation < 0 || revision < 0 || option <= 0
                    || basis.isEmpty() || basis.size() > 8 || basis.stream().anyMatch(n -> n <= 0))
                throw new IllegalArgumentException("Invalid reply");
            basis = Set.copyOf(basis);
        }

        public boolean matches(Query open, long tick) {
            return open.window().contains(tick) && queryId == open.id() && generation == open.generation()
                && contextToken == open.contextToken() && revision == open.revision()
                && open.options().contains(option) && open.basis().containsAll(basis);
        }
    }

    boolean trySubmit(Query query);
    Optional<Reply> poll(long queryId);
    void cancel(long queryId);
}
