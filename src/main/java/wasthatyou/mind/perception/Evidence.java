package wasthatyou.mind.perception;

import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;

/** Direct, episode-scoped evidence. Only the admission boundary issues these values.
 * No promotion, storage, confidence weighting or inference in phase one. */
public final class Evidence {
    public enum Confidence { INDIRECT, DIRECT, CORROBORATED }

    private final long id;
    private final Observation report;
    private final long acquiredAt;

    Evidence(long id, Observation report, long acquiredAt) {
        if (id <= 0 || !report.validity().contains(acquiredAt))
            throw new IllegalArgumentException("Invalid admission");
        this.id = id;
        this.report = report;
        this.acquiredAt = acquiredAt;
    }

    public Version version() { return Version.V1; }
    public long id() { return id; }
    public Observation report() { return report; }
    public long acquiredAt() { return acquiredAt; }
    public Confidence confidence() { return Confidence.DIRECT; }
    public Context context() { return report.origin().context(); }

    @Override public boolean equals(Object other) {
        return other instanceof Evidence e && id == e.id && acquiredAt == e.acquiredAt && report.equals(e.report);
    }

    @Override public int hashCode() {
        return java.util.Objects.hash(id, report, acquiredAt);
    }

    public boolean permits(Context context, Observation.Purpose purpose, long at) {
        return report.finding() == Observation.Finding.DETECTED
            && context().equals(context) && report.origin().source().purpose == purpose
            && acquiredAt <= at && report.validity().contains(at);
    }
}
