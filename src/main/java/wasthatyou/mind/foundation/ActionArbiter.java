package wasthatyou.mind.foundation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.foundation.Arbitration.Resolution;
import wasthatyou.mind.foundation.Arbitration.State;
import wasthatyou.mind.foundation.DecisionTrace.Stage;
import wasthatyou.mind.knowledge.Knowledge;
import wasthatyou.mind.knowledge.SharedKnowledge;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.reasoning.Planner.Plan;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Capability.Stop;
import wasthatyou.mind.tools.Execution;
import wasthatyou.mind.tools.Execution.Accepted;
import wasthatyou.mind.tools.Execution.Receipt;
import wasthatyou.mind.tools.Execution.Rejected;

/** One exclusive MOTION slot per session. A confirmed terminal is the only live-session release. */
final class ActionArbiter {
    private record Cached(ActionRequest request, Optional<Receipt> receipt) {}

    private final Context.Session session;
    private final ToolRegistry tools;
    private final SharedKnowledge memory;
    private final Function<ActionRequest, Optional<Refusal>> validate;
    private final DecisionTrace trace;
    private final Map<Long, Cached> receipts = new LinkedHashMap<>();
    private State state = State.FREE;
    private long highWater;
    private long stoppingAt;
    private long lastTerminal;
    private Plan plan;
    private ActionRequest current;
    private Accepted accepted;
    private Stop stopping;
    private boolean pollPending;

    ActionArbiter(Context.Session session, ToolRegistry tools, SharedKnowledge memory,
                  Function<ActionRequest, Optional<Refusal>> validate, DecisionTrace trace) {
        this.session = session;
        this.tools = tools;
        this.memory = memory;
        this.validate = validate;
        this.trace = trace;
    }

    State state() { return state; }
    Optional<Plan> continuing() { return state == State.RUNNING ? Optional.of(plan) : Optional.empty(); }
    long activeId() { return current == null ? 0 : current.sequence(); }

    private Optional<Receipt> remember(ActionRequest request, Receipt receipt) {
        var answer = Optional.ofNullable(receipt);
        receipts.put(request.sequence(), new Cached(request, answer));
        if (receipts.size() > 64) receipts.remove(receipts.keySet().iterator().next());
        return answer;
    }

    /** Pure lookup, including attempts whose dispatch could not be confirmed. */
    Optional<Receipt> replay(ActionRequest request, long tick) {
        if (!session.equals(request.context().session())) throw new IllegalArgumentException("Foreign session");
        var cached = receipts.get(request.sequence());
        if (cached == null || !cached.request().equals(request)) throw new IllegalArgumentException("Unknown or conflicting request");
        trace.action(tick, Stage.REPLAY, request, null, null, null);
        return cached.receipt();
    }

    Optional<Receipt> start(Plan proposal, long sequence, long tick) {
        var request = proposal.request(sequence);
        if (!session.equals(request.context().session()) || request.capability() != Capability.INVESTIGATE_SAMPLE)
            throw new IllegalArgumentException("Outside simulation scope");
        if (sequence <= highWater) return replay(request, tick);
        highWater = sequence;
        var veto = state != State.FREE ? Optional.of(Refusal.BUSY) : validate.apply(request);
        if (veto.isPresent()) {
            trace.action(tick, Stage.REJECTED, request, veto.get(), null, null);
            return remember(request, new Rejected(Version.V1, request, tick, veto.get()));
        }
        // Occupy before crossing the adapter boundary. A lost receipt is not proof of refusal.
        current = request;
        plan = proposal;
        state = State.RUNNING;
        pollPending = true;
        try {
            var receipt = tools.submit(request);
            if (!request.equals(receipt.request()) || receipt.at() != tick)
                throw new IllegalArgumentException("Receipt mismatch");
            if (receipt instanceof Rejected rejection) {
                pollPending = false;
                trace.action(tick, Stage.REJECTED, request, rejection.reason(), null, null);
                release();
            } else {
                accepted = (Accepted) receipt;
                trace.action(tick, Stage.ACCEPTED, current, null, null, null);
            }
            return remember(request, receipt);
        } catch (RuntimeException failure) {
            state = State.ISOLATED;
            stopping = Stop.AUTHORITY_REVOKED;
            trace.action(tick, Stage.ISOLATED, request, Refusal.ADAPTER_FAILURE, stopping, null);
            return remember(request, null);
        }
    }

    void cancel(Stop reason, long tick) {
        if (state != State.RUNNING) return;
        stopping = reason;
        stoppingAt = tick;
        state = State.CANCELLING;
        trace.action(tick, Stage.CANCEL, current, null, reason, null);
        try {
            tools.cancel(new Execution.Cancellation(Version.V1, accepted, reason));
        } catch (RuntimeException failure) {
            state = State.ISOLATED;
            trace.action(tick, Stage.ISOLATED, current, Refusal.ADAPTER_FAILURE, reason, null);
        }
    }

    private void checkContinuation(Context focus, long tick) {
        if (state != State.RUNNING) return;
        var context = current.context();
        if (tick >= current.window().end()) cancel(Stop.DEADLINE, tick);
        else if (!context.dimension().equals(focus.dimension())) cancel(Stop.DIMENSION_CHANGED, tick);
        else if (context.mode() != focus.mode()) cancel(Stop.MODE_CHANGED, tick);
        else if (!context.equals(focus)) cancel(Stop.STALE, tick);
        else {
            // Revision changes are normal. Compare the exact basis against the latest projection.
            var sample = current.evidence().orElseThrow();
            var latest = memory.reader(context, Purpose.INVESTIGATE).snapshot();
            var fact = latest.lookup(Knowledge.Address.of(sample.report())).entry();
            if (fact.isEmpty() || !fact.get().evidence().equals(Optional.of(sample))
                    || fact.get().validity().end() < current.window().end()) {
                cancel(Stop.STALE, tick);
                return;
            }
            var snapshot = tools.inspect(context, current.capability());
            if (!snapshot.ready() || snapshot.revision() != current.manifestRevision()) {
                trace.action(tick, Stage.REJECTED, current, snapshot.refusal().orElse(Refusal.WRONG_REVISION), null, null);
                cancel(Stop.AUTHORITY_REVOKED, tick);
            }
        }
    }

    Optional<Resolution> reconcile(Context focus, long tick) {
        checkContinuation(focus, tick);
        if (!pollPending) return Optional.empty();
        // A matching terminal leaves one follow-up poll for duplicates, never an idle polling loop.
        // A lost receipt or unconfirmed cancellation must keep polling until cleanup.
        pollPending = current != null;
        if (state == State.CANCELLING && tick - stoppingAt >= 20) {
            state = State.ISOLATED;
            trace.action(tick, Stage.ISOLATED, current, null, stopping, null);
        }
        List<Execution.Result> results;
        try {
            results = tools.results();
        } catch (RuntimeException failure) {
            if (current != null) trace.action(tick, Stage.FAULT, current, Refusal.ADAPTER_FAILURE, stopping, null);
            cancel(Stop.AUTHORITY_REVOKED, tick);
            return Optional.empty();
        }

        Resolution terminal = null;
        for (var result : results) {
            var ack = result.acceptance();
            var request = ack.request();
            if (!session.equals(request.context().session()) || request.capability() != Capability.INVESTIGATE_SAMPLE)
                continue;
            if (current == null || !current.equals(request) || result.at() > tick
                    || (accepted != null && !accepted.equals(ack))
                    || (accepted == null && ack.at() != request.window().start())) {
                var entry = receipts.get(request.sequence());
                boolean duplicate = request.sequence() <= lastTerminal && entry != null
                    && entry.receipt().equals(Optional.of(ack));
                trace.action(tick, duplicate ? Stage.DUPLICATE : Stage.UNMATCHED, request, null, null, null);
                continue;
            }
            if (accepted == null) remember(current, ack);
            terminal = new Resolution(result, Optional.ofNullable(stopping));
            var stage = stopping != null && !(result.outcome() instanceof Execution.Interrupted)
                ? Stage.LATE : Stage.TERMINAL;
            trace.action(tick, stage, current, null, stopping, result.outcome());
            lastTerminal = current.sequence();
            release();
        }
        return Optional.ofNullable(terminal);
    }

    private void release() {
        state = State.FREE;
        plan = null;
        current = null;
        accepted = null;
        stopping = null;
    }

    void close(long tick) {
        cancel(Stop.SESSION_ENDED, tick);
        receipts.clear();
        release();
    }
}
