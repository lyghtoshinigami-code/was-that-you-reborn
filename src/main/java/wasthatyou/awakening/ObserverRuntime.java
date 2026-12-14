package wasthatyou.awakening;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.foundation.SoundObserver.Review;
import wasthatyou.mind.foundation.SoundObserver.Sample;
import wasthatyou.mind.foundation.SoundObserver.Summary;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.reasoning.ShadowPlanner;
import wasthatyou.mind.tools.Capability;
import wasthatyou.mind.tools.Identifier;
import wasthatyou.mind.tools.Manifestation;
import wasthatyou.persistence.MemoryStorage;

/** One save owns a historical projection and successive transient observation windows. */
public final class ObserverRuntime implements AutoCloseable {
    public enum State { OFF, STARTING, ACTIVE, SUSPENDED, CLOSED }
    public enum Fault { NONE, SETUP, ADAPTER, CORE, BUDGET, STORAGE }

    public record Peak(long nanos, long tick, int samples, int pending, boolean reviewed) {}

    private final Thread owner = Thread.currentThread();
    private UUID opening;
    private final MemoryStorage storage;
    private RegionalMemory archive;
    private int restored;
    private long previouslyPromoted;
    private Peak peak = new Peak(0, 0, 0, 0, false);
    private final Set<String> dimensions;
    private final LongSupplier timer;
    private final List<Sample> input = new ArrayList<>(SoundObserver.CAPTURE_LIMIT);
    private TickBudget budget = new TickBudget();
    private SoundObserver observer;
    private State state = State.OFF;
    private Fault fault = Fault.NONE;
    private long generation, adapterNanos, dropped;
    private boolean captureLoss;
    private int windowTick, capturePeak, occupiedAtBoundary, lastGrowth;
    private Summary frozen;
    private List<Review> history = List.of();

    public ObserverRuntime(Context.Identity identity, UUID opening, Set<String> dimensions) {
        this(identity, opening, dimensions, System::nanoTime);
    }

    // Package-only deterministic time source for tests. No injected provider is loaded by Fabric.
    ObserverRuntime(Context.Identity identity, UUID opening, Set<String> dimensions, LongSupplier timer) {
        this.storage = null;
        this.archive = new RegionalMemory(identity);
        this.opening = Objects.requireNonNull(opening);
        this.dimensions = Set.copyOf(dimensions);
        this.timer = Objects.requireNonNull(timer);
    }

    public ObserverRuntime(Set<String> dimensions, MemoryStorage storage) {
        this.storage = Objects.requireNonNull(storage);
        this.dimensions = Set.copyOf(dimensions);
        timer = System::nanoTime;
    }

    Optional<ShadowPlanner.Evaluation> evaluation() {
        return active() ? observer.evaluation() : Optional.empty();
    }
    Optional<ShadowPlanner.Evaluation> currentExperiment() {
        return active() ? observer.currentExperiment() : Optional.empty();
    }
    Optional<ShadowPlanner.Evaluation> lastExperiment() {
        return active() ? observer.lastExperiment() : Optional.empty();
    }
    List<Manifestation.Availability> requirements(Manifestation form) {
        return active() ? observer.requirements(form) : List.of();
    }
    List<Episode> episodes() {
        if (archive != null) return archive.episodes().snapshot();
        var status = storageStatus();
        return status == null || status.committed() == null ? List.of() : status.committed().episodes();
    }
    boolean testing() { return active() && archive.episodes().pending().isPresent(); }

    public Peak peak() { return peak; }
    MemoryStorage.Status storageStatus() { return storage == null ? null : storage.status(); }

    record Counts(int restored, int active, int occupied, long ticks, long newPromotions, RegionalMemory.Totals totals) {}

    Counts counts() {
        if (archive != null) return new Counts(restored, archive.active(), archive.occupied(), archive.tick(),
            archive.totals().promoted() - previouslyPromoted, archive.totals());
        var status = storageStatus();
        var image = status == null ? null : status.committed();
        if (image == null) return null;
        int supported = (int) image.records().stream().filter(f -> f.state() == RegionalMemory.State.CORROBORATED).count();
        return new Counts(status.restored() ? image.records().size() : 0, supported, image.records().size(),
            image.tick(), 0, image.totals());
    }

    public State state() { return state; }
    public Fault fault() { return fault; }
    public boolean active() { return state == State.ACTIVE; }
    public long generation() { return generation; }
    public int capturePeak() { return capturePeak; }
    public int buffered() { return input.size(); }
    public int lastGrowth() { return lastGrowth; }
    public long dropped() { return dropped; }
    public TickBudget.Snapshot performance() { return budget.snapshot(); }
    public Summary summary() { return active() ? observer.summary() : frozen; }
    public List<Review> history() { return active() ? observer.history() : history; }

    public List<Identifier> unavailable() {
        return active() ? observer.unavailable()
            : java.util.Arrays.stream(Capability.values()).map(c -> c.key).toList();
    }

    public void enable() {
        if (Thread.currentThread() != owner || active() || state == State.CLOSED) return;
        if (state != State.STARTING) reset();
        try {
            if (storage != null) {
                var status = storage.status();
                if (!status.writable()) {
                    switch (status.state()) {
                        case ABSENT -> {
                            state = State.STARTING;
                            storage.create();
                        }
                        case LOADING, CREATING -> state = State.STARTING;
                        default -> suspend(Fault.STORAGE);
                    }
                    return;
                }
                if (archive == null) {
                    archive = new RegionalMemory(status.committed());
                    opening = status.opening();
                    restored = status.restored() ? archive.occupied() : 0;
                    previouslyPromoted = archive.totals().promoted();
                }
            }
            generation = Math.incrementExact(generation);
            var scope = new Context.Session(archive.identity(), opening, generation, Context.Environment.OBSERVER);
            observer = new SoundObserver(scope, dimensions, archive);
            state = State.ACTIVE;
        } catch (RuntimeException invalidSetup) {
            suspend(Fault.SETUP);
        }
    }

    public void disable() {
        if (Thread.currentThread() != owner || state == State.CLOSED || state == State.OFF) return;
        release();
        if (storage != null) storage.flush();
        reset();
        state = State.OFF;
    }

    /** Called only after ordinary game sound passed the local Pursuer's full acceptance checks. */
    public void acceptedSound(String dimension, double x, double y, double z, long started) {
        acceptedSound(dimension, x, y, z, started, Ambience.UNKNOWN);
    }

    public void acceptedSound(String dimension, double x, double y, double z, long started, Ambience ambient) {
        if (Thread.currentThread() != owner || !active()) return;
        try {
            if (input.size() >= SoundObserver.CAPTURE_LIMIT || !dimensions.contains(dimension)) {
                captureLoss = true;
                if (dropped < Long.MAX_VALUE) dropped++;
            } else {
                var cell = Cell.fromBlock(block(x), block(y), block(z));
                input.add(new Sample(dimension, cell, ambient));
                capturePeak = Math.max(capturePeak, input.size());
            }
            adapterNanos = Math.addExact(adapterNanos, elapsed(started));
        } catch (RuntimeException failure) {
            suspend(Fault.ADAPTER);
        }
    }

    private static int block(double value) {
        if (!Double.isFinite(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid sound sample");
        return (int) Math.floor(value);
    }

    private long elapsed(long start) {
        long result = timer.getAsLong() - start;
        if (result < 0) throw new IllegalStateException("Invalid measurement");
        return result;
    }

    public void endTick(long started) {
        if (Thread.currentThread() != owner) return;
        if (state == State.STARTING) {
            enable();
            return;
        }
        if (!active()) return;
        Fault phase = Fault.STORAGE;
        try {
            if (storage != null && !storage.status().writable()) {
                suspend(Fault.STORAGE);
                return;
            }
            phase = Fault.ADAPTER;
            long before = timer.getAsLong();
            long overhead = before - started;
            if (overhead < 0) throw new IllegalStateException("Invalid tick start");
            phase = Fault.CORE;
            observer.tick(input, captureLoss);
            captureLoss = false;
            if (storage != null) {
                phase = Fault.STORAGE;
                storage.dirty(archive);
            }
            phase = Fault.ADAPTER;
            long core = elapsed(before);
            long cleanup = timer.getAsLong();
            if (core > peak.nanos()) peak = new Peak(core, observer.ticks(), input.size(),
                observer.pending(), observer.reviewedThisTick());
            input.clear();
            if (++windowTick == TickBudget.WINDOW) {
                windowTick = 0;
                int occupied = observer.summary().knowledge().occupied();
                lastGrowth = occupied - occupiedAtBoundary;
                occupiedAtBoundary = occupied;
            }
            long adapter = Math.addExact(adapterNanos, Math.addExact(overhead, elapsed(cleanup)));
            adapterNanos = 0;
            if (budget.record(core, adapter)) suspend(Fault.BUDGET);
        } catch (RuntimeException failure) {
            if (storage != null && (phase == Fault.CORE || phase == Fault.STORAGE))
                storage.abortRevision();
            suspend(phase);
        }
    }

    public void adapterFailure() {
        if (Thread.currentThread() == owner && active()) suspend(Fault.ADAPTER);
    }

    private void suspend(Fault cause) {
        state = State.SUSPENDED;
        fault = cause;
        if (observer != null) {
            try {
                frozen = observer.summary();
                history = observer.history();
            } catch (RuntimeException ignored) {
                frozen = null;
                history = List.of();
            }
        }
        release();
    }

    private void release() {
        input.clear();
        adapterNanos = 0;
        if (observer != null) {
            var closing = observer;
            observer = null;
            closing.close();
        }
    }

    private void reset() {
        budget = new TickBudget();
        peak = new Peak(0, 0, 0, 0, false);
        windowTick = capturePeak = occupiedAtBoundary = lastGrowth = 0;
        dropped = 0;
        captureLoss = false;
        fault = Fault.NONE;
        frozen = null;
        history = List.of();
    }

    @Override public void close() {
        if (Thread.currentThread() != owner || state == State.CLOSED) return;
        release();
        reset();
        state = State.CLOSED;
        if (storage != null) storage.close();
        archive = null;
    }
}
