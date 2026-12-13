package wasthatyou.mind.foundation;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.reasoning.DecisionEngine;
import wasthatyou.mind.reasoning.Reasoner;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Execution;

/** Local correlations only. No argument, context, location, private identifier or adapter text. */
public final class DecisionTrace {
    public enum Stage { OPTION, DECISION, ACCEPTED, REJECTED, CANCEL, FAULT, ISOLATED,
                        TERMINAL, LATE, DUPLICATE, UNMATCHED, REPLAY }
    public enum Operation { WAIT, INVESTIGATE_SAMPLE }

    /** Optional event-specific columns are null when inapplicable. Zero is never an evidence/request ID. */
    public record Event(Version version, long tick, long revision, Stage stage, long request, long evidence,
                        long captured, long deadline, Operation operation, DecisionEngine.Choice choice,
                        DecisionEngine.Reason reason, Capability.Refusal refusal, Capability.Stop stop,
                        Capability.Effect expected, Execution.Outcome observed, int insufficient,
                        int attempted, int deferred) {}

    public record Snapshot(List<Event> events, Map<Stage, Long> totals, long overwritten) {
        public Snapshot {
            events = List.copyOf(events);
            totals = Map.copyOf(totals);
        }
    }

    private final boolean enabled;
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private final EnumMap<Stage, Long> totals = new EnumMap<>(Stage.class);
    private long overwritten;

    DecisionTrace(boolean enabled) { this.enabled = enabled; }

    private void record(Event event) {
        if (events.size() == 256) {
            events.removeFirst();
            if (overwritten < Long.MAX_VALUE) overwritten++;
        }
        events.addLast(event);
        totals.compute(event.stage(), (key, count) ->
            count == null ? 1L : count == Long.MAX_VALUE ? count : count + 1);
    }

    void decision(Reasoner.Situation situation, DecisionEngine.Decision decision, long request) {
        if (!enabled) return;
        for (var option : decision.considered()) {
            boolean wait = option.evidenceId() == 0;
            record(new Event(Version.V1, situation.tick(), situation.revision(), Stage.OPTION,
                request, option.evidenceId(), option.observedAt(), 0,
                wait ? Operation.WAIT : Operation.INVESTIGATE_SAMPLE, null, option.reason(),
                option.refusal().orElse(null), null, wait ? null : Capability.Effect.ARRIVAL, null, 0, 0, 0));
        }
        var plan = decision.plan().orElse(null);
        record(new Event(Version.V1, situation.tick(), situation.revision(), Stage.DECISION, request,
            plan == null ? 0 : plan.goal().id(), plan == null ? 0 : plan.premises().getFirst().report().validity().start(),
            plan == null ? 0 : plan.deadline(), plan == null ? Operation.WAIT : Operation.INVESTIGATE_SAMPLE,
            decision.choice(), decision.reason(), null, null, plan == null ? null : plan.goal().expected(), null,
            situation.insufficient(), situation.alreadyTried(), situation.deferred()));
    }

    void action(long tick, Stage stage, ActionRequest request, Capability.Refusal refusal,
                Capability.Stop stop, Execution.Outcome outcome) {
        if (!enabled) return;
        record(new Event(Version.V1, tick, request.intent().knowledgeRevision(), stage, request.sequence(),
            request.intent().trigger().cause(), request.evidence().orElseThrow().report().validity().start(),
            request.window().end(), Operation.INVESTIGATE_SAMPLE, null, null, refusal, stop,
            request.intent().goal().expected(), outcome, 0, 0, 0));
    }

    Snapshot snapshot() { return new Snapshot(List.copyOf(events), totals, overwritten); }
    void clear() { events.clear(); totals.clear(); overwritten = 0; }
}
