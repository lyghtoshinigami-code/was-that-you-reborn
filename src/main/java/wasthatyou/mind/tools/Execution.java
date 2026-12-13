package wasthatyou.mind.tools;

import java.util.Objects;
import java.util.Set;
import wasthatyou.mind.domain.Version;

/** Values for future executor boundaries. No leases are acquired or released by this class. */
public final class Execution {
    private Execution() {}

    public sealed interface Receipt permits Accepted, Rejected {
        Version version();
        ActionRequest request();
        long at();
    }

    public record Accepted(Version version, ActionRequest request, long at, long lease) implements Receipt {
        public Accepted {
            Objects.requireNonNull(version);
            if (!request.window().contains(at) || lease <= 0)
                throw new IllegalArgumentException("Invalid acceptance");
        }
    }

    public record Rejected(Version version, ActionRequest request, long at,
                           Capability.Refusal reason) implements Receipt {
        public Rejected {
            Objects.requireNonNull(version);
            Objects.requireNonNull(reason);
            if (at < request.window().start()) throw new IllegalArgumentException("Invalid rejection");
        }
    }

    public record Cancellation(Version version, Accepted acceptance, Capability.Stop reason) {
        public Cancellation {
            Objects.requireNonNull(version);
            Objects.requireNonNull(acceptance);
            Objects.requireNonNull(reason);
        }
    }

    public sealed interface Outcome permits Success, Failure, Interrupted {}
    public record Success(Capability.Effect effect) implements Outcome {
        public Success { Objects.requireNonNull(effect); }
    }
    public record Failure(Capability.Failure reason) implements Outcome {
        public Failure { Objects.requireNonNull(reason); }
    }
    public record Interrupted(Capability.Stop reason) implements Outcome {
        public Interrupted { Objects.requireNonNull(reason); }
    }

    /** References are local to the originating context. Admission must still validate each report. */
    public record ObservationRef(long sequence, Capability.Output kind) {
        public ObservationRef {
            Objects.requireNonNull(kind);
            if (sequence <= 0) throw new IllegalArgumentException("Invalid observation reference");
        }
    }

    public record Result(Version version, Accepted acceptance, long at, Outcome outcome,
                         int routeRequests, Set<ObservationRef> observations) {
        public Result {
            Objects.requireNonNull(version);
            Objects.requireNonNull(outcome);
            var request = acceptance.request();
            var capability = request.capability();
            if (at < acceptance.at() || routeRequests < 0 || observations.size() > 8)
                throw new IllegalArgumentException("Invalid result cost or time");
            long elapsed = Math.min(at, request.window().end() - 1) - acceptance.at() + 1;
            if (routeRequests > elapsed * capability.cost().maxRouteRequestsPerTick())
                throw new IllegalArgumentException("Route budget exceeded");
            if (at >= request.window().end() && !(outcome instanceof Interrupted))
                throw new IllegalArgumentException("Expired action");
            if (outcome instanceof Interrupted stop && stop.reason() == Capability.Stop.DEADLINE
                    && at < request.window().end())
                throw new IllegalArgumentException("Premature timeout");
            if (outcome instanceof Success success && capability.effect != success.effect())
                throw new IllegalArgumentException("Wrong effect");
            if (outcome instanceof Failure failure && !capability.failures().contains(failure.reason()))
                throw new IllegalArgumentException("Undeclared failure");
            observations = Set.copyOf(observations);
            if (observations.stream().map(ObservationRef::sequence).distinct().count() != observations.size())
                throw new IllegalArgumentException("Conflicting observation references");
            for (var ref : observations) {
                if (!capability.evidenceTypes.contains(ref.kind()))
                    throw new IllegalArgumentException("Undeclared observation");
            }
        }

        public long ticks() { return at - acceptance.at(); }
    }
}
