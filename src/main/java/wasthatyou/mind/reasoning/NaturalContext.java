package wasthatyou.mind.reasoning;

import java.util.EnumSet;
import java.util.Set;
import wasthatyou.mind.knowledge.EpisodicMemory.Pattern;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.perception.Observation.Claim;

/** Contextual interpretation, not a sensor. An unfamiliar cell says nothing about player exploration. */
public record NaturalContext(Set<Signal> signals, Ambience ambience, Pattern prior) {
    public enum Signal {
        ACTIVITY, UNFAMILIAR_REGION, FAMILIAR_REGION, REGIONAL_VARIATION, RETURN,
        DAY, NIGHT, SKY_CHANGE, WORLD_CHANGE, CONFLICT, INCOMPLETE
    }

    /** A consumer may only use a facet with a real evidence path. No inferred progress or block ownership. */
    public enum Facet {
        SKY_CYCLE(Proof.ACCEPTED_SKY), REGIONAL_DISCOVERY(Proof.REGIONAL_HISTORY),
        AMBIENT_ACTIVITY(Proof.ACCEPTED_SOUND), SKY_ILLUMINATION(Proof.ACCEPTED_SKY),
        PLAYER_EXPLORATION(Proof.WITNESSED_TRAVERSAL), CONSTRUCTION(Proof.WITNESSED_BLOCK_CHANGE),
        BLOCK_LIGHT(Proof.LOCAL_LIGHT_COMPARISON), VANILLA_PROGRESSION(Proof.PUBLIC_MILESTONE),
        MANIFESTATION_OUTCOME(Proof.CONTROLLER_RECEIPT);

        public enum Proof {
            ACCEPTED_SKY, REGIONAL_HISTORY, ACCEPTED_SOUND, WITNESSED_TRAVERSAL, WITNESSED_BLOCK_CHANGE,
            LOCAL_LIGHT_COMPARISON, PUBLIC_MILESTONE, CONTROLLER_RECEIPT
        }

        public final Proof required;
        public final boolean supported;
        Facet(Proof required) {
            this.required = required;
            supported = switch (required) {
                case ACCEPTED_SKY, REGIONAL_HISTORY, ACCEPTED_SOUND -> true;
                default -> false;
            };
        }
    }

    public NaturalContext { signals = Set.copyOf(signals); }
    public boolean has(Signal signal) { return signals.contains(signal); }

    static NaturalContext interpret(Reasoner.Situation view, RegionalMemory memory, boolean incomplete) {
        var signals = EnumSet.noneOf(Signal.class);
        if (incomplete) signals.add(Signal.INCOMPLETE);
        if (view.candidates().isEmpty())
            return new NaturalContext(signals, Ambience.UNKNOWN, new Pattern(0, 0, 0, false, false));
        var context = view.context();
        if (!context.session().identity().equals(memory.identity())) throw new IllegalArgumentException("Foreign history");
        var basis = view.candidates().getFirst().premise();
        var cell = basis.report().cell();
        var ambient = basis.report().ambience();
        var prior = memory.episodes().pattern(context.dimension(), cell, ambient);
        signals.add(Signal.ACTIVITY);
        if (ambient.cycle() == Ambience.Cycle.DAY) signals.add(Signal.DAY);
        if (ambient.cycle() == Ambience.Cycle.NIGHT) signals.add(Signal.NIGHT);
        if (memory.history(memory.identity(), context.dimension(), cell, Claim.SOUND_AT).isPresent())
            signals.add(Signal.FAMILIAR_REGION);
        else signals.add(Signal.UNFAMILIAR_REGION);
        if (prior.revisited()) signals.add(Signal.RETURN);
        if (prior.changed()) signals.add(Signal.WORLD_CHANGE);
        if (prior.same() > 0 && prior.different() > 0) signals.add(Signal.CONFLICT);
        boolean comparedSky = false;
        for (var candidate : view.candidates()) {
            if (candidate.premise() == basis) continue;
            var report = candidate.premise().report();
            if (!report.cell().equals(cell)) signals.add(Signal.REGIONAL_VARIATION);
            else if (!comparedSky) {
                // Only the closest earlier witness counts. Don't repeat one transition on every review.
                comparedSky = true;
                if (ambient.changedFrom(report.ambience())) signals.add(Signal.SKY_CHANGE);
            }
        }
        return new NaturalContext(signals, ambient, prior);
    }
}
