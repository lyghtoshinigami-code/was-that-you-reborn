package wasthatyou;

import java.time.Duration;

/** CPU admission shared by local inference engines, independent of their private queues. */
public final class InferenceBudget {
    public static final InferenceBudget LOCAL = new InferenceBudget();

    public enum Engine { QWEN, WHISPER }

    private Lease active;
    private int waitingWhisper;

    public synchronized Lease tryAcquire(Engine engine) {
        if (active != null || engine == Engine.QWEN && waitingWhisper > 0) return null;
        active = new Lease(engine);
        return active;
    }

    /** At most one audio frame can wait; called only on the recognition worker. */
    public synchronized Lease awaitWhisper(Duration budget) throws InterruptedException {
        if (waitingWhisper != 0) return null;
        waitingWhisper++;
        try {
            long deadline = System.nanoTime() + budget.toNanos();
            while (active != null) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) return null;
                wait(Math.max(1, remaining / 1_000_000));
            }
            return System.nanoTime() < deadline ? tryAcquire(Engine.WHISPER) : null;
        } finally {
            waitingWhisper--;
        }
    }

    public synchronized boolean occupied() { return active != null; }

    public final class Lease implements AutoCloseable {
        private final Engine engine;

        private Lease(Engine engine) { this.engine = engine; }

        public Engine engine() { return engine; }

        @Override public void close() {
            synchronized (InferenceBudget.this) {
                if (active == this) {
                    active = null;
                    InferenceBudget.this.notifyAll();
                }
            }
        }
    }
}
