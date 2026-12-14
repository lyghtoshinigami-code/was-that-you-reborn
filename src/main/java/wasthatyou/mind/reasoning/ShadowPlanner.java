package wasthatyou.mind.reasoning;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.Episode.*;
import wasthatyou.mind.knowledge.EpisodicMemory.Pattern;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.tools.Manifestation;
import static wasthatyou.mind.reasoning.NaturalContext.Signal.*;

/** Plans a falsifiable observation. No action request, executor handle, random score or world query. */
public final class ShadowPlanner {
    public enum Priority { PROTECT, RESOLVE, INVESTIGATE, OBSERVE, FALLBACK }
    public enum Reason {
        NO_BASIS, PRESSURE, CONTINUE_TRIAL, NO_NEW_WITNESS, LIMITED_WINDOW, SKY_CHANGED,
        COMPETING_OUTCOMES, COUNTEREXAMPLES, NOVEL_REGION, KNOWN_REGION, PREVIOUS_VISIT,
        VARIABLE_ACTIVITY, SEEK_CORROBORATION, AVOID_UNNECESSARY_BODY, WAIT_FOR_EVIDENCE
    }
    public enum Requirement { FRESH_CANONICAL_SOUND, SAME_CONTEXT, INDEPENDENT_FOLLOW_UP, NO_BODY }
    public enum Completion { COMPARE_SIGNAL, KEEP_ABSENT }
    public enum Stop { DEADLINE, NEW_CONTEXT, LOST_COVERAGE, INVALIDATED, SESSION_END }
    public record Intention(Strategy strategy, Priority priority, Reason reason, Confidence confidence,
                            long evidence, long captured, long deadline, Manifestation consideredForm) {
        public Motive motive() { return strategy.motive; }
        public List<Requirement> requirements() {
            return strategy.passive() ? List.of(Requirement.NO_BODY) : List.of(Requirement.FRESH_CANONICAL_SOUND,
                Requirement.SAME_CONTEXT, Requirement.INDEPENDENT_FOLLOW_UP);
        }
        public Completion completion() { return strategy.passive() ? Completion.KEEP_ABSENT : Completion.COMPARE_SIGNAL; }
        public List<Stop> abandonment() {
            return strategy.passive() ? List.of(Stop.NEW_CONTEXT, Stop.SESSION_END)
                : List.of(Stop.DEADLINE, Stop.NEW_CONTEXT, Stop.LOST_COVERAGE, Stop.INVALIDATED, Stop.SESSION_END);
        }
    }
    public enum Disposition {
        SELECTED, LOWER_PRIORITY, LESS_SUPPORT, STABLE_TIE, INSUFFICIENT_WINDOW, ALREADY_USED, BUSY, COVERAGE
    }
    public record Alternative(Intention intention, Disposition disposition) {}
    public record Evaluation(long tick, long revision, NaturalContext context, List<Alternative> alternatives,
                             Intention selected, Optional<Forecast> forecast, DecisionEngine.Reason executionGate) {
        public Evaluation { alternatives = List.copyOf(alternatives); }
        public Version version() { return Version.V1; }
    }

    private static int support(Intention goal, Pattern prior) {
        if (goal.strategy().passive()) return 0;
        return goal.strategy().forecast() == Forecast.SAME_REGION ? prior.same() : prior.different();
    }

    private static boolean preferable(Intention option, Intention incumbent, Pattern prior) {
        int priority = option.priority().compareTo(incumbent.priority());
        if (priority != 0) return priority < 0;
        int comparison = Integer.compare(support(option, prior), support(incumbent, prior));
        if (comparison != 0) return comparison > 0;
        return option.strategy().name().compareTo(incumbent.strategy().name()) < 0;
    }

    public Evaluation evaluate(Reasoner.Situation view, DecisionEngine.Decision gate,
                               RegionalMemory history, boolean incomplete) {
        if (gate.choice() != DecisionEngine.Choice.WAIT || gate.plan().isPresent())
            throw new IllegalStateException("Shadow authority violation");
        var context = NaturalContext.interpret(view, history, incomplete);
        var basis = view.candidates().isEmpty() ? null : view.candidates().getFirst().premise();
        long tick = view.tick();
        long captured = basis == null ? 0 : basis.report().validity().start();
        long id = basis == null ? 0 : basis.id();
        long deadline = basis == null ? tick + 1 : Math.min(tick + Episode.HORIZON, basis.report().validity().end());
        var confidence = context.has(FAMILIAR_REGION) ? Confidence.CORROBORATED : Confidence.DIRECT;
        var choices = new ArrayList<Intention>();
        boolean busy = history.episodes().pending().isPresent();
        boolean used = basis != null && !history.episodes().fresh(basis);
        Reason wait = basis == null ? Reason.NO_BASIS : busy ? Reason.CONTINUE_TRIAL : used ? Reason.NO_NEW_WITNESS
            : deadline - tick <= Episode.MIN_GAP ? Reason.LIMITED_WINDOW : Reason.WAIT_FOR_EVIDENCE;
        choices.add(new Intention(Strategy.REMAIN_IDLE, wait == Reason.WAIT_FOR_EVIDENCE
            ? Priority.FALLBACK : Priority.PROTECT, wait, basis == null ? Confidence.UNKNOWN : confidence,
            id, captured, tick + 1, Manifestation.ABSENT));
        if (basis != null) {
            choices.add(new Intention(Strategy.HOLD_BACK, incomplete ? Priority.PROTECT : Priority.FALLBACK,
                incomplete ? Reason.PRESSURE : Reason.AVOID_UNNECESSARY_BODY, confidence, id, captured, deadline,
                Manifestation.ABSENT));
            if (context.has(SKY_CHANGE) || context.has(WORLD_CHANGE))
                choices.add(new Intention(Strategy.EXPLAIN_CHANGE, Priority.RESOLVE, Reason.SKY_CHANGED, confidence,
                    id, captured, deadline, Manifestation.ENVIRONMENT));
            if (context.prior().different() > 0)
                choices.add(new Intention(Strategy.TEST_ALTERNATIVE, Priority.RESOLVE, Reason.COUNTEREXAMPLES,
                    confidence, id, captured, deadline, Manifestation.ABSENT));
            // A return witnessed in a closed trial can motivate comparison even when a burst
            // prevented regional consolidation. Only the latter raises premise confidence.
            if (context.has(UNFAMILIAR_REGION) && !context.has(RETURN))
                choices.add(new Intention(Strategy.EXPLORE, Priority.INVESTIGATE, Reason.NOVEL_REGION,
                    confidence, id, captured, deadline, Manifestation.PURSUER));
            if (context.has(FAMILIAR_REGION) || context.prior().same() > 0)
                choices.add(new Intention(Strategy.WATCH_FAMILIAR, Priority.OBSERVE, Reason.KNOWN_REGION,
                    confidence, id, captured, deadline, Manifestation.OTHER_PRESENCE));
            if (context.has(RETURN) && context.prior().same() < 2)
                choices.add(new Intention(Strategy.REVISIT, Priority.OBSERVE, Reason.PREVIOUS_VISIT,
                    confidence, id, captured, deadline, Manifestation.OTHER_PRESENCE));
            if (context.has(CONFLICT) || context.has(REGIONAL_VARIATION) || !context.has(FAMILIAR_REGION))
                choices.add(new Intention(Strategy.TEST_RECURRENCE, context.has(CONFLICT) ? Priority.RESOLVE
                    : context.has(REGIONAL_VARIATION) ? Priority.INVESTIGATE : Priority.OBSERVE,
                    context.has(CONFLICT) ? Reason.COMPETING_OUTCOMES : context.has(REGIONAL_VARIATION)
                        ? Reason.VARIABLE_ACTIVITY : Reason.SEEK_CORROBORATION,
                    confidence, id, captured, deadline, Manifestation.ABSENT));
        }
        var winner = choices.getFirst();
        for (var option : choices)
            if (preferable(option, winner, context.prior())) winner = option;
        var alternatives = new ArrayList<Alternative>();
        for (var option : choices) {
            var disposition = option == winner ? Disposition.SELECTED
                : !option.strategy().passive() && incomplete ? Disposition.COVERAGE
                : !option.strategy().passive() && busy ? Disposition.BUSY
                : !option.strategy().passive() && used ? Disposition.ALREADY_USED
                : !option.strategy().passive() && deadline - tick <= Episode.MIN_GAP ? Disposition.INSUFFICIENT_WINDOW
                : option.priority() != winner.priority() ? Disposition.LOWER_PRIORITY
                : support(option, context.prior()) < support(winner, context.prior()) ? Disposition.LESS_SUPPORT
                : Disposition.STABLE_TIE;
            alternatives.add(new Alternative(option, disposition));
        }
        return new Evaluation(tick, view.revision(), context, alternatives, winner,
            winner.strategy().passive() ? Optional.empty() : Optional.of(winner.strategy().forecast()), gate.reason());
    }
}
