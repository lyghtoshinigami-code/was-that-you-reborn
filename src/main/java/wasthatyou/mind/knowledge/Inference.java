package wasthatyou.mind.knowledge;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.knowledge.Knowledge.Entry;
import wasthatyou.mind.knowledge.Knowledge.Kind;
import wasthatyou.mind.knowledge.Knowledge.Proposal;
import wasthatyou.mind.knowledge.Knowledge.Rule;
import wasthatyou.mind.perception.Evidence.Confidence;
import wasthatyou.mind.perception.Observation.Finding;
import wasthatyou.mind.perception.Observation.Source;

/** Pure checks on a bounded batch. No callbacks to tools and no premise search. */
final class Inference {
    private Inference() {}

    /** Atomic rejection of ambiguous or cyclic graphs, including forward references. */
    static Optional<List<Proposal>> ordered(List<Proposal> proposals) {
        var remaining = new LinkedHashMap<Address, Proposal>();
        for (var proposal : proposals)
            if (remaining.putIfAbsent(proposal.output(), proposal) != null) return Optional.empty();
        var result = new ArrayList<Proposal>();
        while (!remaining.isEmpty()) {
            var next = remaining.values().stream()
                .filter(p -> p.parents().stream().noneMatch(remaining::containsKey)).findFirst();
            if (next.isEmpty()) return Optional.empty();
            result.add(next.get());
            remaining.remove(next.get().output());
        }
        return Optional.of(result);
    }

    static Optional<Entry> evaluate(Proposal proposal, long tick, Function<Address, Entry> lookup) {
        var output = proposal.output();
        var sources = EnumSet.noneOf(Source.class);
        var parents = new ArrayList<Entry>();
        long end = Long.MAX_VALUE;
        long latest = -1;
        int depth = 0;
        for (var address : proposal.parents()) {
            var entry = lookup.apply(address);
            if (entry == null || !entry.validity().contains(tick) || entry.depth() >= 4
                    || !address.context().equals(output.context()) || address.claim() != output.claim()
                    || !address.cell().equals(output.cell()) || entry.kind() == Kind.HYPOTHESIS
                    || entry.evidence().filter(e -> e.report().finding() == Finding.REFUTED).isPresent()
                    || (!parents.isEmpty() && parents.getFirst().purpose() != entry.purpose()))
                return Optional.empty();
            parents.add(entry);
            sources.addAll(entry.sources());
            latest = Math.max(latest, address.observedAt());
            end = Math.min(end, entry.validity().end());
            depth = Math.max(depth, entry.depth() + 1);
        }
        if (latest != output.observedAt()) return Optional.empty();
        var first = parents.getFirst();
        boolean valid = switch (output.rule()) {
            case OCCURRENCE -> false;
            case REGIONAL_SIGNAL -> parents.size() == 1 && first.kind() == Kind.FACT;
            case REPEATED_SIGNAL -> parents.size() == 2
                && parents.stream().allMatch(e -> e.address().rule() == Rule.REGIONAL_SIGNAL)
                && first.address().observedAt() != parents.getLast().address().observedAt();
            case POSSIBLE_RECURRENCE -> parents.size() == 1 && first.address().rule() == Rule.REPEATED_SIGNAL;
        };
        if (!valid) return Optional.empty();
        return Optional.of(new Entry(proposal.version(), output, new Window(tick, end), Confidence.INDIRECT,
            first.purpose(), sources, Optional.empty(), proposal.parents(), depth));
    }
}
