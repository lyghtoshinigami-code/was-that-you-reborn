package wasthatyou.persistence;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.knowledge.RegionalMemory.Snapshot;
import wasthatyou.persistence.MemoryStorage.State;
import wasthatyou.persistence.MemoryStorage.Status;

/** A single worker, one in-flight image and at most one superseding checkpoint, never a world reference. */
final class ArchiveWorker implements AutoCloseable {
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1), Thread.ofPlatform().daemon().name("wty-mind-archive").factory());
    private final WorldStore store;
    private final AtomicReference<Snapshot> pending = new AtomicReference<>();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private volatile Status report = new Status(State.LOADING, null, null, false, 0, 0, 0, 0, 0);
    private boolean closed;
    private volatile boolean abandoned;

    ArchiveWorker(Path root) { this(new WorldStore(root)); }

    ArchiveWorker(WorldStore store) {
        this.store = store;
        executor.execute(this::load);
    }

    Status status() {
        var current = report;
        return abandoned ? withState(current, State.WRITE_FAILED) : current;
    }

    private void load() {
        long start = System.nanoTime();
        try {
            UUID opening = UUID.randomUUID();
            var image = store.open();
            report = new Status(image == null ? State.ABSENT : State.READY, opening, image, image != null,
                store.bytes(), 0, System.nanoTime() - start, 0, 0);
        } catch (ArchiveCodec.UnsupportedFormat newer) {
            phase(State.INCOMPATIBLE);
        } catch (RuntimeException | IOException failure) {
            phase(State.UNREADABLE);
        }
    }

    private void phase(State state) { report = withState(report, state); }

    private static Status withState(Status old, State state) {
        return new Status(state, old.opening(), old.committed(), old.restored(), old.bytes(),
            old.saves(), old.readNanos(), old.lastWriteNanos(), old.peakWriteNanos());
    }

    void create() {
        if (closed || report.state() != State.ABSENT) return;
        phase(State.CREATING);
        executor.execute(() -> {
            try {
                write(new RegionalMemory(new Identity(UUID.randomUUID())).snapshot());
            } catch (RuntimeException | IOException failure) {
                phase(State.WRITE_FAILED);
            }
        });
    }

    void enqueue(Snapshot image) {
        if (closed || !report.writable()) return;
        pending.set(image);
        if (scheduled.compareAndSet(false, true)) executor.execute(this::drain);
    }

    private void drain() {
        do {
            try {
                Snapshot image;
                while (!abandoned && report.writable() && (image = pending.getAndSet(null)) != null) {
                    if (image.equals(report.committed())) continue;
                    phase(State.SAVING);
                    write(image);
                }
            } catch (RuntimeException | IOException failure) {
                phase(State.WRITE_FAILED);
                pending.set(null);
            } finally {
                scheduled.set(false);
            }
            // A checkpoint may have arrived just as the previous pass observed an empty slot.
        } while (!abandoned && report.writable() && pending.get() != null && scheduled.compareAndSet(false, true));
    }

    private void write(Snapshot image) throws IOException {
        var old = report;
        long start = System.nanoTime();
        store.save(image);
        long elapsed = System.nanoTime() - start;
        report = new Status(State.READY, old.opening(), image, old.restored(), store.bytes(), old.saves() + 1,
            old.readNanos(), elapsed, Math.max(elapsed, old.peakWriteNanos()));
    }

    void abandon() {
        abandoned = true;
        pending.set(null);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                abandoned = true;
                executor.shutdownNow();
            } else if (report.writable() || report.state() == State.ABSENT) phase(State.CLOSED);
        } catch (InterruptedException interrupted) {
            abandoned = true;
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
