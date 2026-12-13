package wasthatyou.mind.foundation;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.foundation.Arbitration.Resolution;
import wasthatyou.mind.foundation.Arbitration.State;
import wasthatyou.mind.knowledge.Knowledge.Changes;
import wasthatyou.mind.knowledge.SharedKnowledge;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.reasoning.DecisionEngine;
import wasthatyou.mind.reasoning.DecisionEngine.Choice;
import wasthatyou.mind.reasoning.DecisionEngine.Decision;
import wasthatyou.mind.reasoning.Reasoner;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Capability.Stop;
import wasthatyou.mind.tools.Execution.Receipt;

/** Single, opt-in simulation loop per session. It cannot be constructed for a game session. */
public final class Simulation {
    public record Frame(long tick, long revision, Optional<Decision> decision, Optional<Receipt> receipt,
                        Optional<Resolution> terminal, State state) {}

    private final Context.Session scope;
    private final LogicalClock clock;
    private final SharedKnowledge memory;
    private final ToolRegistry tools;
    private final Reasoner reasoner = new Reasoner();
    private final DecisionEngine decisions = new DecisionEngine();
    private final DecisionTrace trace;
    private final ActionArbiter arbiter;
    // At most one new sample per ten ticks, with at most 400 ticks of admissible life.
    private final Map<Long, Long> attempted = new HashMap<>();
    private long sequence;
    private long lastDecision = -1;
    private Frame previous;
    private Context lastContext;

    Simulation(Context.Session scope, LogicalClock clock, SharedKnowledge memory, ToolRegistry tools,
               Function<ActionRequest, Optional<Refusal>> validate, boolean diagnostics) {
        if (scope.environment() != Context.Environment.SIMULATION)
            throw new IllegalStateException("Game dispatch disabled");
        this.scope = scope;
        this.clock = clock;
        this.memory = memory;
        this.tools = tools;
        trace = new DecisionTrace(diagnostics);
        arbiter = new ActionArbiter(scope, tools, memory, validate, trace);
    }

    /** Publish pending observations first. Explicit changes may already have been drained by the owner. */
    public Frame step(Context focus) {
        long tick = clock.tick();
        if (!scope.equals(focus.session())) throw new IllegalArgumentException("Foreign focus");
        if (previous != null && previous.tick() == tick) {
            if (!focus.equals(lastContext)) throw new IllegalStateException("Only one focus per tick");
            return previous;
        }
        memory.advance(Changes.empty(memory.revision()));
        var terminal = arbiter.reconcile(focus, tick);
        Optional<Receipt> receipt = Optional.empty();
        Optional<Decision> decision = Optional.empty();
        attempted.values().removeIf(deadline -> deadline <= tick);
        if (terminal.isEmpty() && (lastDecision < 0 || tick - lastDecision >= 10)) {
            lastDecision = tick;
            var view = memory.reader(focus, Purpose.INVESTIGATE).snapshot();
            var continuing = arbiter.continuing();
            var situation = reasoner.examine(view, attempted.keySet(), continuing.isPresent());
            var selected = decisions.choose(situation, tools, continuing, arbiter.state() != State.FREE);
            decision = Optional.of(selected);
            if (selected.choice() == Choice.START) sequence = Math.incrementExact(sequence);
            trace.decision(situation, selected, selected.choice() == Choice.START ? sequence : arbiter.activeId());
            if (selected.choice() == Choice.START) {
                var plan = selected.plan().orElseThrow();
                attempted.put(plan.goal().id(), plan.intent().deadline());
                receipt = arbiter.start(plan, sequence, tick);
            }
        }
        lastContext = focus;
        previous = new Frame(tick, memory.revision(), decision, receipt, terminal, arbiter.state());
        return previous;
    }

    public Optional<Receipt> replay(ActionRequest request) {
        return arbiter.replay(request, clock.tick());
    }

    public void cancel(Stop reason) {
        long tick = clock.tick();
        if (Objects.requireNonNull(reason) == Stop.DEADLINE)
            throw new IllegalArgumentException("Only the clock can expire a plan");
        arbiter.cancel(reason, tick);
    }

    public State state() { clock.tick(); return arbiter.state(); }
    public DecisionTrace.Snapshot diagnostics() { clock.tick(); return trace.snapshot(); }

    void close(long tick) {
        arbiter.close(tick);
        attempted.clear();
        previous = null;
        lastContext = null;
        trace.clear();
    }
}
