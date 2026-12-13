package wasthatyou.mind.reasoning;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Arguments;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Intent;
import wasthatyou.mind.tools.ToolPort;

/** This phase can describe an ordered plan but only builds a single investigation step. */
public final class Planner {
    public enum Condition { PREMISES_VALID, SAME_CONTEXT, EXECUTOR_AVAILABLE, EXCLUSIVE_RESOURCE, BEFORE_DEADLINE }
    public enum Alternative { WAIT }
    public record Step(Capability capability, int manifestRevision, Arguments parameters, Window window) {
        public Step {
            Objects.requireNonNull(window);
            if (manifestRevision <= 0 || !capability.parameters.isInstance(parameters))
                throw new IllegalArgumentException("Invalid step");
        }
        /** Each future step declares its own claims. Only one motion claim is authorized today. */
        public Set<Capability.Resource> resources() {
            return capability.cost().slots() == 0 ? Set.of() : Set.of(capability.resource);
        }

        public Capability.Effect expected() { return capability.effect; }
        public Set<Capability.Stop> cancelOn() { return capability.cancelOn(); }
    }

    public record Plan(Version version, Intent intent, List<Evidence> premises, List<Step> steps) {
        public Plan {
            Objects.requireNonNull(version);
            premises = List.copyOf(premises);
            steps = List.copyOf(steps);
            if (premises.size() != 1 || steps.size() != 1 || steps.getFirst().capability() != intent.candidate()
                    || !(steps.getFirst().parameters() instanceof Arguments.Investigate args)
                    || !premises.getFirst().equals(args.sample()) || args.sample().id() != intent.trigger().cause()
                    || !args.sample().context().equals(intent.context()) || steps.getFirst().window().end() > intent.deadline()
                    || intent.candidate() != Capability.INVESTIGATE_SAMPLE
                    || steps.getFirst().window().start() < intent.trigger().validity().start()
                    || steps.getFirst().window().duration() > args.maxTicks()
                    || steps.getFirst().window().duration() < 2)
                throw new IllegalArgumentException("Unsupported plan or mismatched premise");
        }

        public Intent.Goal goal() { return intent.goal(); }
        public Set<Condition> conditions() { return Set.of(Condition.values()); }
        public List<Alternative> alternatives() { return List.of(Alternative.WAIT); }
        public long deadline() { return steps.getLast().window().end(); }
        public ActionRequest request(long sequence) {
            var step = steps.getFirst();
            return new ActionRequest(version, sequence, intent, step.manifestRevision(), step.window(), step.parameters());
        }
    }

    public Plan plan(Reasoner.Candidate candidate, ToolPort.Snapshot state, long tick) {
        var intent = candidate.intent();
        var tool = intent.candidate();
        if (!state.ready() || state.capability() != tool || state.tick() != tick
                || !state.context().equals(intent.context()) || intent.deadline() - tick <= 1
                || tool != Capability.INVESTIGATE_SAMPLE)
            throw new IllegalArgumentException("Ineligible plan");
        long duration = Math.min(tool.cost().maxTicks(), intent.deadline() - tick);
        var parameters = new Arguments.Investigate(candidate.premise(), Math.toIntExact(duration));
        var step = new Step(tool, state.revision(), parameters, new Window(tick, tick + duration));
        return new Plan(Version.V1, intent, List.of(candidate.premise()), List.of(step));
    }
}
