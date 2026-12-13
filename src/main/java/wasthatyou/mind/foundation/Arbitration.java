package wasthatyou.mind.foundation;

import java.util.Objects;
import java.util.Optional;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Execution;

/** A late result can confirm cleanup, but can never satisfy a cancelled objective. */
public final class Arbitration {
    private Arbitration() {}
    public enum State { FREE, RUNNING, CANCELLING, ISOLATED }

    public record Resolution(Execution.Result observed, Optional<Capability.Stop> cancellation) {
        public Resolution {
            Objects.requireNonNull(observed);
            Objects.requireNonNull(cancellation);
        }

        public boolean objectiveMet() {
            return cancellation.isEmpty() && observed.outcome() instanceof Execution.Success;
        }
    }
}
