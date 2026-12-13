package wasthatyou.mind;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.tools.ActionRequest;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Capability.Refusal;
import wasthatyou.mind.tools.Execution.*;
import wasthatyou.mind.tools.Tool;
import wasthatyou.mind.tools.ToolPort;
import static wasthatyou.mind.domain.Version.V1;
import static wasthatyou.mind.tools.Capability.INVESTIGATE_SAMPLE;

/** Scripted executor only in the test tree. No automatic success. */
final class MotionFixture implements ToolPort {
    final List<Result> pending = new ArrayList<>();
    Refusal unavailable;
    Refusal veto;
    Refusal reject;
    Runnable duringSubmit = () -> {};
    Runnable duringCancel = () -> {};
    Runnable duringDrain = () -> {};
    Accepted last;
    Cancellation cancellation;
    int submissions;
    int validations;
    int cancellations;
    int reads;
    int polls;

    @Override public Manifest describe() {
        return new Manifest(V1, Tool.PURSUER, 1, Set.of(INVESTIGATE_SAMPLE));
    }

    @Override public Snapshot snapshot(Context context, Capability capability, long tick) {
        reads++;
        return new Snapshot(V1, context, tick, 1, capability, Optional.ofNullable(unavailable));
    }

    @Override public Optional<Refusal> validate(ActionRequest request, long tick) {
        validations++;
        return Optional.ofNullable(veto);
    }

    @Override public Receipt submit(ActionRequest request) {
        submissions++;
        if (reject != null) return new Rejected(V1, request, request.window().start(), reject);
        last = new Accepted(V1, request, request.window().start(), submissions);
        duringSubmit.run();
        return last;
    }

    @Override public void cancel(Cancellation request) {
        cancellations++;
        cancellation = request;
        duringCancel.run();
    }

    @Override public List<Result> drain() {
        polls++;
        duringDrain.run();
        var batch = List.copyOf(pending);
        pending.clear();
        return batch;
    }

    Result arrival(long tick) {
        return new Result(V1, last, tick, new Success(Capability.Effect.ARRIVAL), 1, Set.of());
    }

    void acknowledgeCancellation(long tick) {
        pending.add(new Result(V1, last, tick, new Interrupted(cancellation.reason()), 0, Set.of()));
    }
}
