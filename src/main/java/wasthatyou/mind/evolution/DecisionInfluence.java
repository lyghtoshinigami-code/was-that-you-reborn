package wasthatyou.mind.evolution;

import java.util.List;
import java.util.Optional;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.reasoning.DecisionEngine;
import wasthatyou.mind.tools.Execution;

/** Future advisory evidence for equivalent eligible options only. No hook is active in this phase. */
public interface DecisionInfluence {
    record Review(Version version, DecisionEngine.Decision decision, Execution.Result result) {
        public Review {
            java.util.Objects.requireNonNull(version);
            var request = result.acceptance().request();
            if (decision.choice() != DecisionEngine.Choice.START
                    || !decision.plan().orElseThrow().request(request.sequence()).equals(request))
                throw new IllegalArgumentException("Unrelated outcome");
        }
    }

    Optional<Long> preferredEvidence(List<DecisionEngine.Option> equivalent,
                                     List<KnowledgeViews.Disposition> traits,
                                     List<KnowledgeViews.Motivation> motives,
                                     ExperienceHistory experiences, Optional<Experience.Reflection> reflection);
}
