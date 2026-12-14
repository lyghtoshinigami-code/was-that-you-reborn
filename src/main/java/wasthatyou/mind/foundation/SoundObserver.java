package wasthatyou.mind.foundation;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.diagnostics.Diagnostics.Code;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.knowledge.KnowledgeMetrics;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.perception.Observation;
import wasthatyou.mind.perception.Observation.Origin;
import wasthatyou.mind.perception.ObservationInbox;
import wasthatyou.mind.reasoning.DecisionEngine;
import wasthatyou.mind.reasoning.Reasoner;
import wasthatyou.mind.reasoning.ShadowPlanner;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Identifier;
import wasthatyou.mind.tools.Manifestation;

/**
 * Read-only composition. One queue and revision stream for the whole opening.
 * No executor, adapter callback, plan submission, world object or private sensor is exposed.
 */
public final class SoundObserver implements AutoCloseable {
    public static final int HISTORY = 64;
    public static final int CAPTURE_LIMIT = ObservationInbox.PER_TICK;
    public static final int SOUND_TTL = 400;

    public record Sample(String dimension, Cell cell, Ambience ambience) {
        public Sample(String dimension, Cell cell) { this(dimension, cell, Ambience.UNKNOWN); }
    }
    public record Review(long tick, long revision, long evidence, long captured, long deadline,
                         int considered, int deferred, DecisionEngine.Reason reason,
                         Optional<Capability.Refusal> refusal) {}
    public record Summary(long ticks, long reviews, long intents, int pending, int peakQueue,
                          long unknownDimension, KnowledgeMetrics knowledge) {}

    private final List<Identifier> unavailable;
    private final Map<String, Origin> origins = new HashMap<>();
    private final LinkedHashSet<Context> pendingReview = new LinkedHashSet<>();
    private final ArrayDeque<Review> recent = new ArrayDeque<>();
    private final Reasoner reasoning = new Reasoner();
    private final DecisionEngine decisions = new DecisionEngine();
    private final MindSession mind;
    private final RegionalMemory memory;
    private final ShadowPlanner planner = new ShadowPlanner();
    private ShadowPlanner.Evaluation evaluation, pendingChoice, closedChoice;
    private long lastTrial;
    private final Map<Manifestation, List<Manifestation.Availability>> forms;
    private long tick, sequence, reviews, intents, unknownDimension;
    private long lastReview = -10;
    private int peakQueue;
    private boolean closed;

    public SoundObserver(Context.Session scope, Set<String> dimensions) {
        this(scope, dimensions, new RegionalMemory(scope.identity()));
    }

    public SoundObserver(Context.Session scope, Set<String> dimensions, RegionalMemory archive) {
        if (scope.environment() != Context.Environment.OBSERVER || dimensions.isEmpty()
                || dimensions.size() > ObservationInbox.MAX_ORIGINS)
            throw new IllegalArgumentException("Invalid observation scope");
        for (var dimension : dimensions) {
            var context = new Context(scope, dimension, 1, Context.Mode.ORDINARY);
            origins.put(dimension, new Origin(context, Observation.Source.PURSUER_SOUND));
        }
        mind = new MindSession(scope, () -> tick, Set.copyOf(origins.values()), true);
        // Registration is sealed in this mode. Establish availability once for this generation.
        var context = origins.values().iterator().next().context();
        unavailable = mind.tools().catalog().stream().map(capability -> {
            if (mind.tools().inspect(context, capability).ready())
                throw new IllegalStateException("Unexpected binding in observer catalog");
            return capability.key;
        }).toList();
        var descriptions = new java.util.EnumMap<Manifestation, List<Manifestation.Availability>>(Manifestation.class);
        for (var form : Manifestation.values()) descriptions.put(form, form.describe(context, mind.tools()));
        forms = Map.copyOf(descriptions);
        memory = archive;
        mind.attachHistory(memory);
    }

    public long ticks() { return tick; }
    public boolean reviewedThisTick() { return lastReview == tick; }
    public int pending() { return mind.pending(); }

    public Optional<ShadowPlanner.Evaluation> evaluation() { return Optional.ofNullable(evaluation); }

    public List<Manifestation.Availability> requirements(Manifestation form) { return forms.get(form); }

    public Optional<ShadowPlanner.Evaluation> currentExperiment() { return Optional.ofNullable(pendingChoice); }

    /** Only the actual choice that opened the last closed trial, never a later idle evaluation. */
    public Optional<ShadowPlanner.Evaluation> lastExperiment() {
        return memory.episodes().latest().filter(item -> item.opened() == lastTrial).map(item -> closedChoice);
    }

    public void tick(List<Sample> sounds) { tick(sounds, false); }

    public void tick(List<Sample> sounds, boolean captureLoss) {
        if (closed) throw new IllegalStateException("Observer closed");
        if (sounds.size() > CAPTURE_LIMIT) throw new IllegalArgumentException("Capture budget exceeded");
        tick = Math.incrementExact(tick);
        if (captureLoss) mind.markCaptureLoss();
        for (var sample : sounds) {
            var origin = origins.get(sample.dimension());
            if (origin == null) {
                unknownDimension++;
                mind.markCaptureLoss();
                continue;
            }
            var observation = new Observation(Version.V1, origin, ++sequence, new Window(tick, tick + SOUND_TTL),
                sample.cell(), 0, Observation.Finding.DETECTED, sample.ambience());
            var code = mind.publisher(origin).publish(observation);
            if (code != Code.QUEUED && code != Code.OVERFLOW)
                throw new IllegalStateException("Invalid observation stream");
        }
        peakQueue = Math.max(peakQueue, mind.pending());
        for (var item : mind.drain()) pendingReview.add(item.context());
        if (pendingChoice != null && memory.episodes().pending().isEmpty()) {
            closedChoice = pendingChoice;
            pendingChoice = null;
            lastTrial = memory.episodes().latest().orElseThrow().opened();
        }
        if (!pendingReview.isEmpty() && tick - lastReview >= 10) {
            // Rotate between dimensions with fresh admissions. A quiet dimension does not cause retries.
            review(pendingReview.removeFirst());
            lastReview = tick;
        }
    }

    private void review(Context focus) {
        var view = mind.reader(focus, Observation.Purpose.INVESTIGATE).snapshot();
        var situation = reasoning.examine(view, Set.of(), false);
        var decision = decisions.choose(situation, mind.tools(), Optional.empty(), false);
        if (decision.choice() != DecisionEngine.Choice.WAIT || decision.plan().isPresent())
            throw new IllegalStateException("Unexpected authority in shadow mode");
        var candidates = situation.candidates();
        var first = candidates.isEmpty() ? null : candidates.getFirst();
        evaluation = planner.evaluate(situation, decision, memory, mind.incomplete());
        if (evaluation.forecast().isPresent()) {
            if (!mind.startTrial(first.premise(), evaluation.selected().strategy(),
                    evaluation.forecast().orElseThrow(), evaluation.selected().confidence()))
                throw new IllegalStateException("Shadow premise no longer admissible");
            pendingChoice = evaluation;
        }
        intents = Math.addExact(intents, candidates.size());
        reviews++;
        if (recent.size() == HISTORY) recent.removeFirst();
        recent.addLast(new Review(tick, view.revision(), first == null ? 0 : first.premise().id(),
            first == null ? 0 : first.premise().report().validity().start(),
            first == null ? 0 : first.intent().deadline(), candidates.size(), situation.deferred(),
            decision.reason(), decision.considered().stream().flatMap(o -> o.refusal().stream()).findFirst()));
    }

    public List<Identifier> unavailable() { return unavailable; }
    public List<Review> history() { return List.copyOf(recent); }

    public Summary summary() {
        return new Summary(tick, reviews, intents, mind.pending(), peakQueue, unknownDimension, mind.knowledgeMetrics());
    }

    @Override public void close() {
        if (closed) return;
        mind.close();
        closed = true;
        evaluation = pendingChoice = closedChoice = null;
        pendingReview.clear();
        origins.clear();
        recent.clear();
    }
}
