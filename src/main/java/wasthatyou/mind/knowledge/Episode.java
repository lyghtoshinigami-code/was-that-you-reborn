package wasthatyou.mind.knowledge;

import java.util.Objects;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.perception.Ambience;

/**
 * One closed, non-executing trial. The prediction concerns the next qualifying
 * accepted sound, never the location, intention or absence of a player.
 */
public record Episode(String dimension, Cell region, Ambience ambience, long premise, long opened,
                      long closed, Strategy strategy, Forecast expected, Observation observed,
                      Confidence confidence) {
    public static final int MIN_GAP = 40;
    public static final int HORIZON = 200;
    public static final int SIGNAL_LIFETIME = 400;

    public enum Motive { CURIOSITY, UNDERSTANDING, FAMILIARITY, PRESERVATION, ADAPTATION, PRESENCE, INVESTIGATION }
    public enum Strategy {
        EXPLORE(Motive.CURIOSITY), EXPLAIN_CHANGE(Motive.UNDERSTANDING),
        WATCH_FAMILIAR(Motive.FAMILIARITY), HOLD_BACK(Motive.PRESERVATION),
        TEST_ALTERNATIVE(Motive.ADAPTATION), REVISIT(Motive.PRESENCE),
        TEST_RECURRENCE(Motive.INVESTIGATION), REMAIN_IDLE(Motive.PRESERVATION);

        public final Motive motive;
        Strategy(Motive motive) { this.motive = motive; }
        public Forecast forecast() {
            if (passive()) throw new IllegalStateException("No forecast for a passive choice");
            return this == TEST_ALTERNATIVE ? Forecast.DIFFERENT_REGION : Forecast.SAME_REGION;
        }
        public boolean passive() { return this == HOLD_BACK || this == REMAIN_IDLE; }
    }
    public enum Forecast { SAME_REGION, DIFFERENT_REGION }
    public enum Observation { SAME_REGION, DIFFERENT_REGION, AMBIGUOUS, CONTEXT_CHANGED, EXPIRED, LOST_COVERAGE, INVALIDATED }
    public enum Confidence { UNKNOWN, DIRECT, CORROBORATED }
    public enum Verdict { SUPPORTED, REFUTED, INCONCLUSIVE }
    public enum Belief { RECURRENCE_POSSIBLE, SHIFT_POSSIBLE, UNRESOLVED }

    public Episode {
        Objects.requireNonNull(region);
        Objects.requireNonNull(ambience);
        Objects.requireNonNull(expected);
        Objects.requireNonNull(observed);
        Objects.requireNonNull(confidence);
        region.validateRegion(dimension);
        if (confidence == Confidence.UNKNOWN || strategy.passive() || strategy.forecast() != expected
                || premise < 1 || premise > opened || opened - premise >= SIGNAL_LIFETIME
                || closed <= opened || closed - opened > HORIZON || closed - premise > SIGNAL_LIFETIME)
            throw new IllegalArgumentException("Invalid episode");
        long duration = Math.min(HORIZON, SIGNAL_LIFETIME - (opened - premise));
        if (duration <= MIN_GAP || (observed == Observation.EXPIRED && closed - opened != duration)
                || (observed != Observation.INVALIDATED && observed != Observation.EXPIRED && closed - opened >= duration)
                || (observed == Observation.SAME_REGION || observed == Observation.DIFFERENT_REGION
                || observed == Observation.AMBIGUOUS) && closed - opened < MIN_GAP)
            throw new IllegalArgumentException("Invalid observation interval");
    }

    public Version version() { return Version.V1; }

    public Verdict verdict() {
        return switch (observed) {
            case SAME_REGION -> expected == Forecast.SAME_REGION ? Verdict.SUPPORTED : Verdict.REFUTED;
            case DIFFERENT_REGION -> expected == Forecast.DIFFERENT_REGION ? Verdict.SUPPORTED : Verdict.REFUTED;
            default -> Verdict.INCONCLUSIVE;
        };
    }

    public Belief belief() {
        return switch (observed) {
            case SAME_REGION -> Belief.RECURRENCE_POSSIBLE;
            case DIFFERENT_REGION -> Belief.SHIFT_POSSIBLE;
            default -> Belief.UNRESOLVED;
        };
    }

    Episode revoked() {
        return new Episode(dimension, region, ambience, premise, opened, closed, strategy, expected,
            Observation.INVALIDATED, confidence);
    }
}
