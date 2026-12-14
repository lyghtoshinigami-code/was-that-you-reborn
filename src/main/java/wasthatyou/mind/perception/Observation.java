package wasthatyou.mind.perception;

import java.util.Objects;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;

/** Raw report. Only the composition root can bind an origin to an inbox. */
public record Observation(Version version, Origin origin, long sequence, Window validity, Cell cell,
                          long cause, Finding finding, Ambience ambience) {
    public Observation(Version version, Origin origin, long sequence, Window validity, Cell cell,
                       long cause, Finding finding) {
        this(version, origin, sequence, validity, cell, cause, finding, Ambience.UNKNOWN);
    }

    /** Zero denotes missing causal correlation. REFUTED requires an explicit counter-observation. */
    public Observation(Version version, Origin origin, long sequence, Window validity, Cell cell) {
        this(version, origin, sequence, validity, cell, 0, Finding.DETECTED);
    }

    public enum Finding { DETECTED, REFUTED }
    public enum Claim { SOUND_AT, SIGHT_AT, PASSAGE_AT, OBSTRUCTION_AT }
    public enum Purpose { INVESTIGATE, OBSERVE, REVIEW_ROUTE }

    // A closed list deliberately excludes voice, administrative positions and player identifiers.
    public enum Source {
        PURSUER_SOUND(Mode.ORDINARY, Claim.SOUND_AT, Purpose.INVESTIGATE),
        PURSUER_SIGHT(Mode.ORDINARY, Claim.SIGHT_AT, Purpose.OBSERVE),
        PURSUER_OBSTRUCTION(Mode.ORDINARY, Claim.OBSTRUCTION_AT, Purpose.REVIEW_ROUTE),
        OTHER_SIGHT(Mode.ORDINARY, Claim.SIGHT_AT, Purpose.OBSERVE),
        OTHER_PASSAGE(Mode.ORDINARY, Claim.PASSAGE_AT, Purpose.OBSERVE),
        OTHER_OBSTRUCTION(Mode.ORDINARY, Claim.OBSTRUCTION_AT, Purpose.REVIEW_ROUTE),
        SILENCE_SOUND(Mode.DEAD_SILENCE, Claim.SOUND_AT, Purpose.INVESTIGATE);

        public final Mode mode;
        public final Claim claim;
        public final Purpose purpose;

        Source(Mode mode, Claim claim, Purpose purpose) {
            this.mode = mode;
            this.claim = claim;
            this.purpose = purpose;
        }
    }

    public record Origin(Context context, Source source) {
        public Origin {
            Objects.requireNonNull(context);
            Objects.requireNonNull(source);
            if (source.mode != context.mode()) throw new IllegalArgumentException("Forbidden modality");
        }
    }

    public Observation {
        Objects.requireNonNull(version);
        Objects.requireNonNull(origin);
        Objects.requireNonNull(validity);
        Objects.requireNonNull(cell);
        Objects.requireNonNull(finding);
        Objects.requireNonNull(ambience);
        if (!Ambience.UNKNOWN.equals(ambience) && origin.source() != Source.PURSUER_SOUND)
            throw new IllegalArgumentException("Unbound environmental annotation");
        if (sequence <= 0 || cause < 0) throw new IllegalArgumentException("Invalid sensor sequence");
        if (origin.source().claim == Claim.SOUND_AT) {
            int limit = origin.source() == Source.SILENCE_SOUND ? 120 : 400;
            if (validity.duration() > limit) throw new IllegalArgumentException("Sound window too long");
        }
    }
}
