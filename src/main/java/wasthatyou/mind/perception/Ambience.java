package wasthatyou.mind.perception;

import java.util.Objects;

/** A bounded annotation of a locally accepted observation. No new source or location query. */
public record Ambience(Cycle cycle, Sky sky) {
    public enum Cycle { UNKNOWN, DAY, NIGHT }
    public enum Sky { UNKNOWN, BRIGHT, DIM }
    public static final Ambience UNKNOWN = new Ambience(Cycle.UNKNOWN, Sky.UNKNOWN);

    public Ambience {
        Objects.requireNonNull(cycle);
        Objects.requireNonNull(sky);
    }

    public boolean changedFrom(Ambience prior) {
        return cycle != Cycle.UNKNOWN && prior.cycle != Cycle.UNKNOWN && cycle != prior.cycle
            || sky != Sky.UNKNOWN && prior.sky != Sky.UNKNOWN && sky != prior.sky;
    }
}
