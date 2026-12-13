package wasthatyou.mind.tools;

import java.util.Objects;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.perception.Evidence;

/** Each capability declares one exact parameter record. No arbitrary maps, entity handles, voice content or file keys. */
public interface Arguments {
    record Investigate(Evidence sample, int maxTicks) implements Arguments {
        public Investigate {
            Objects.requireNonNull(sample);
            if (maxTicks < 1 || maxTicks > 80) throw new IllegalArgumentException("Invalid duration");
        }
    }

    enum View { PERIPHERAL, WATCHER, PASSING }
    record Observe(Cell region, View view) implements Arguments {
        public Observe {
            Objects.requireNonNull(region);
            Objects.requireNonNull(view);
        }
    }

    record Inspect(Cell region) implements Arguments {
        public Inspect { Objects.requireNonNull(region); }
    }

    // Episode and mode already belong to the enclosing context.
    record CurrentContext() implements Arguments {}

    record Transition(long id) implements Arguments {
        public Transition {
            if (id <= 0) throw new IllegalArgumentException("Invalid transition");
        }
    }

    enum SpeechAct { CALL, ACKNOWLEDGE, ASK, ANSWER }
    record Communicate(SpeechAct act) implements Arguments {
        public Communicate { Objects.requireNonNull(act); }
    }

    record Turn(int number, SpeechAct act) implements Arguments {
        public Turn {
            Objects.requireNonNull(act);
            if (number <= 0) throw new IllegalArgumentException("Invalid turn");
        }
    }

    /** Opaque reference, never an authorization in itself. */
    record Interaction(long grantId) implements Arguments {
        public Interaction {
            if (grantId <= 0) throw new IllegalArgumentException("Invalid reference");
        }
    }
}
