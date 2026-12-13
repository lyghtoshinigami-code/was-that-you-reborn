package wasthatyou.mind;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Context.Environment;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.domain.Context.Mode;
import wasthatyou.mind.domain.Context.Session;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.foundation.MindSession;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.perception.Stimulus;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Arguments;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Execution;
import wasthatyou.mind.tools.Intent;
import wasthatyou.mind.tools.Tool;
import wasthatyou.mind.tools.ToolPort;
import static wasthatyou.mind.domain.Version.V1;
import static wasthatyou.mind.tools.Capability.INVESTIGATE_SAMPLE;

final class Fixtures {
    private Fixtures() {}
    static final Session SCOPE = session(1, 7, 4);
    static final Context CONTEXT = new Context(SCOPE, "minecraft:overworld", 3, Mode.ORDINARY);
    static final Origin SOUND = new Origin(CONTEXT, Source.PURSUER_SOUND);

    static Session session(long save, long token, long generation) {
        return new Session(new Identity(new UUID(0, save)), new UUID(0, token), generation, Environment.SIMULATION);
    }

    static final class Clock implements LogicalClock {
        long now;
        Clock(long start) { now = start; }
        @Override public long tick() { return now; }
    }

    record Sensor(Origin origin, Function<Observation, Code> input) {
        Sensor(MindSession mind, Origin origin) { this(origin, mind.input(origin)); }
        Code emit(long sequence, long from, long until) {
            return input.apply(observation(origin, sequence, from, until));
        }
    }

    static Observation observation(Origin origin, long sequence, long from, long until) {
        return new Observation(V1, origin, sequence, new Window(from, until), new Cell(4, 16, -2));
    }

    static Evidence admit(Origin origin) {
        try (var mind = new MindSession(origin.context().session(), () -> 1201, Set.of(origin), false)) {
            new Sensor(mind, origin).emit(31, 1200, 1300);
            return mind.drain().getFirst();
        }
    }

    static Intent intent(Evidence sample) {
        return new Intent(V1, 2, Stimulus.admitted(sample), 18,
            new Intent.Goal(2, Capability.Effect.ARRIVAL), INVESTIGATE_SAMPLE, 1290);
    }

    static ActionRequest request(Evidence sample) {
        return new ActionRequest(V1, 42, intent(sample), 1, new Window(1210, 1290),
            new Arguments.Investigate(sample, 80));
    }

    /** One in-memory fixture. No reservation, world call or action scheduling. */
    static final class Probe implements ToolPort {
        Manifest manifest = new Manifest(V1, Tool.PURSUER, 1, Set.of(INVESTIGATE_SAMPLE));
        Optional<Refusal> refusal = Optional.empty();
        Optional<Refusal> veto = Optional.empty();
        Snapshot override;
        long offset;
        int submits;
        int validations;

        @Override public Manifest describe() { return manifest; }
        @Override public Snapshot snapshot(Context context, Capability capability, long tick) {
            if (override != null) return override;
            return new Snapshot(V1, context, tick + offset, manifest.revision(), capability, refusal);
        }
        @Override public Optional<Refusal> validate(ActionRequest request, long tick) {
            validations++;
            return veto;
        }
        @Override public Execution.Receipt submit(ActionRequest request) {
            submits++;
            return new Execution.Accepted(V1, request, request.window().start(), 8);
        }
        @Override public void cancel(Execution.Cancellation cancellation) {
            throw new AssertionError("No cancellation in phase one");
        }
        @Override public List<Execution.Result> drain() { return List.of(); }
    }
}
