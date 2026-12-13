package wasthatyou.mind.reasoning;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import wasthatyou.mind.reasoning.Planner.Plan;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.ToolKnowledge;
import wasthatyou.mind.tools.ToolPort;

/** Hard eligibility precedes lexicographic preference. No weights or random tie breaks. */
public final class DecisionEngine {
    public enum Choice { WAIT, START, CONTINUE }
    public enum Reason { INSUFFICIENT, ALREADY_TRIED, UNAVAILABLE, RESERVED, CONTINUITY,
                         ELIGIBLE, INSUFFICIENT_WINDOW, OLDER_SIGNAL, HIGHER_COST, STABLE_TIE, SAFE_FALLBACK }
    public record Option(long evidenceId, long observedAt, Reason reason, Optional<Capability.Refusal> refusal) {}
    public record Decision(Choice choice, Reason reason, Optional<Plan> plan, List<Option> considered) {
        public Decision { considered = List.copyOf(considered); }
    }

    private static long captured(Plan plan) { return plan.premises().getFirst().report().validity().start(); }
    private static int cost(Plan plan) { return plan.intent().candidate().cost().slots(); }
    private static final Comparator<Plan> ORDER = Comparator.comparingLong(DecisionEngine::captured).reversed()
        .thenComparingInt(DecisionEngine::cost).thenComparingLong(plan -> plan.goal().id());

    private final Planner planner = new Planner();

    public Decision choose(Reasoner.Situation situation, ToolKnowledge tools, Optional<Plan> continuing, boolean busy) {
        var options = new ArrayList<Option>();
        var candidates = new ArrayList<Plan>();
        // All candidates in this pilot share a capability, context and tick.
        ToolPort.Snapshot state = null;
        for (var candidate : situation.candidates()) {
            var evidence = candidate.premise();
            long at = evidence.report().validity().start();
            if (busy) {
                options.add(new Option(evidence.id(), at, Reason.RESERVED, Optional.empty()));
                continue;
            }
            // A terminal is only reconciled on a subsequent tick, before exclusive expiry.
            if (candidate.intent().deadline() - situation.tick() <= 1) {
                options.add(new Option(evidence.id(), at, Reason.INSUFFICIENT_WINDOW, Optional.empty()));
                continue;
            }
            if (state == null) state = tools.inspect(situation.context(), candidate.intent().candidate());
            if (!state.ready()) options.add(new Option(evidence.id(), at, Reason.UNAVAILABLE, state.refusal()));
            else candidates.add(planner.plan(candidate, state, situation.tick()));
        }
        var best = candidates.stream().min(ORDER);
        for (var plan : candidates) {
            var winner = best.orElseThrow();
            Reason reason = plan == winner ? Reason.ELIGIBLE
                : captured(plan) < captured(winner) ? Reason.OLDER_SIGNAL
                : cost(plan) > cost(winner) ? Reason.HIGHER_COST : Reason.STABLE_TIE;
            options.add(new Option(plan.goal().id(), captured(plan), reason, Optional.empty()));
        }
        var reason = continuing.isPresent() ? Reason.CONTINUITY : busy ? Reason.RESERVED
            : best.isPresent() ? Reason.ELIGIBLE : state != null ? Reason.UNAVAILABLE
            : !options.isEmpty() ? Reason.INSUFFICIENT_WINDOW
            : situation.alreadyTried() > 0 ? Reason.ALREADY_TRIED : Reason.INSUFFICIENT;
        var choice = continuing.isPresent() ? Choice.CONTINUE : best.isPresent() ? Choice.START : Choice.WAIT;
        options.add(new Option(0, 0, choice == Choice.WAIT ? reason : Reason.SAFE_FALLBACK, Optional.empty()));
        return new Decision(choice, reason, continuing.or(() -> best), options);
    }
}
