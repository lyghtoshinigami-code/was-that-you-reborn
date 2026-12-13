package wasthatyou.mind.knowledge;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Evidence.Confidence;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Claim;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.perception.Observation.Source;

/** Typed vocabulary for volatile, episode-local assertions. Only a captured event can create a fact. */
public final class Knowledge {
    private Knowledge() {}

    public enum Kind { FACT, DERIVED, HYPOTHESIS }
    public enum Status { KNOWN, UNKNOWN, STALE }
    public enum Rule {
        OCCURRENCE(Kind.FACT),
        REGIONAL_SIGNAL(Kind.DERIVED),
        REPEATED_SIGNAL(Kind.DERIVED),
        POSSIBLE_RECURRENCE(Kind.HYPOTHESIS);

        public final Kind kind;
        Rule(Kind kind) { this.kind = kind; }
    }

    /** An observation is about a capture instant. Later events have different addresses. */
    public record Address(Context context, Claim claim, Cell cell, long observedAt, Rule rule) {
        public Address {
            Objects.requireNonNull(context);
            Objects.requireNonNull(claim);
            Objects.requireNonNull(cell);
            Objects.requireNonNull(rule);
            if (observedAt < 0) throw new IllegalArgumentException("Negative capture");
        }

        public static Address of(Observation report) {
            return new Address(report.origin().context(), report.origin().source().claim,
                report.cell(), report.validity().start(), Rule.OCCURRENCE);
        }

        public Address with(Rule other) { return new Address(context, claim, cell, observedAt, other); }
    }

    /** Each premise names another entry in the same revision. The writer alone publishes entries. */
    public record Entry(Version version, Address address, Window validity, Confidence confidence,
                        Purpose purpose, Set<Source> sources, Optional<Evidence> evidence,
                        List<Address> parents, int depth) {
        public Entry {
            Objects.requireNonNull(version);
            Objects.requireNonNull(address);
            Objects.requireNonNull(validity);
            Objects.requireNonNull(confidence);
            Objects.requireNonNull(purpose);
            sources = Set.copyOf(sources);
            parents = List.copyOf(parents);
            boolean direct = address.rule() == Rule.OCCURRENCE;
            if (sources.isEmpty() || depth < 0 || depth > 4 || parents.size() > 2
                    || direct != evidence.isPresent() || direct != parents.isEmpty() || direct != (depth == 0))
                throw new IllegalArgumentException("Invalid assertion lineage");
        }

        public Kind kind() { return address.rule().kind; }
        public long acquiredAt() { return validity.start(); }
    }

    /** No publication method accepts an Entry, a confidence level or an unverified fact. */
    public record Proposal(Version version, Address output, List<Address> parents) {
        public Proposal {
            Objects.requireNonNull(version);
            if (output.rule() == Rule.OCCURRENCE || parents.isEmpty() || parents.size() > 2)
                throw new IllegalArgumentException("Invalid derivation shape");
            parents = List.copyOf(parents);
            if (Set.copyOf(parents).size() != parents.size()) throw new IllegalArgumentException("Duplicate premise");
        }
    }

    /** Bounded, optimistic update supplied to the owner at the start of a tick. */
    public record Changes(long revision, Set<Address> withdrawals, List<Proposal> proposals) {
        public Changes {
            if (revision < 0 || withdrawals.size() > 32 || proposals.size() > 8)
                throw new IllegalArgumentException("Invalid change budget");
            withdrawals = Set.copyOf(withdrawals);
            proposals = List.copyOf(proposals);
        }

        public static Changes empty(long revision) { return new Changes(revision, Set.of(), List.of()); }
    }

    /** Occupied slots include tombstones until their original deadlines. No live record is evicted for space. */
    public record Limits(int slots, int staleMarkers, int retentionTicks) {
        public Limits(int slots, int staleMarkers) { this(slots, staleMarkers, 400); }

        public static final Limits DEFAULT = new Limits(256, 64);
        public Limits {
            if (slots < 1 || slots > 1024 || staleMarkers < 0 || staleMarkers > 256
                    || retentionTicks < 1 || retentionTicks > 1200)
                throw new IllegalArgumentException("Invalid memory limits");
        }
    }
}
