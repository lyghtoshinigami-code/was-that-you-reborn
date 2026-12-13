package wasthatyou.mind.tools;

import java.util.List;
import java.util.Optional;
import wasthatyou.mind.domain.Context;

/** Discovery grants neither registration nor execution. */
public interface ToolKnowledge {
    List<Capability> catalog();
    Optional<Capability> find(Identifier key);
    ToolPort.Snapshot inspect(Context context, Capability capability);
}
