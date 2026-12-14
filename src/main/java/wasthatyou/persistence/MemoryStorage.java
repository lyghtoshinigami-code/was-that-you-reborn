package wasthatyou.persistence;

import java.util.UUID;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.knowledge.RegionalMemory.Snapshot;

/** Owner-thread adapter. The worker publishes only immutable images and counters. */
public interface MemoryStorage extends AutoCloseable {
    enum State { LOADING, ABSENT, CREATING, READY, SAVING, UNREADABLE, INCOMPATIBLE, WRITE_FAILED, CLOSED }

    record Status(State state, UUID opening, Snapshot committed, boolean restored, int bytes, long saves,
                  long readNanos, long lastWriteNanos, long peakWriteNanos) {
        public boolean writable() { return state == State.READY || state == State.SAVING; }
    }

    Status status();
    void create();
    void dirty(RegionalMemory memory);
    void flush();
    void abortRevision();
    @Override void close();
}
