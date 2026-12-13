package wasthatyou.awakening;

import java.util.Arrays;

/** One fixed sample ring per component. No sorting, blocking or background jobs in the tick loop. */
public final class TickBudget {
    public static final int WINDOW = 1200;
    public static final long P95_NS = 500_000;
    public static final long P99_NS = 1_000_000;
    public static final int MAX_BREACHES = 3;

    public record Timing(long last, long p50, long p95, long p99, long peak, long lifetimePeak) {}
    public record Snapshot(int samples, long windows, int consecutiveBreaches, Timing core, Timing adapter) {}

    private static final class Series {
        final long[] ring = new long[WINDOW];
        int over95;
        int over99;
        long peak;
        long last;

        void add(int slot, long nanos) {
            if (nanos < 0) throw new IllegalArgumentException("Invalid duration");
            last = ring[slot] = nanos;
            peak = Math.max(peak, nanos);
            if (nanos > P95_NS) over95++;
            if (nanos > P99_NS) over99++;
        }

        boolean finish() {
            // Exactly equivalent to the nearest-rank p95 and p99 checks on a complete window.
            boolean exceeded = over95 > WINDOW / 20 || over99 > WINDOW / 100;
            over95 = over99 = 0;
            return exceeded;
        }

        Timing summary(int count) {
            if (count == 0) return new Timing(0, 0, 0, 0, 0, 0);
            var sorted = Arrays.copyOf(ring, count);
            Arrays.sort(sorted);
            return new Timing(last, sorted[(count * 50 - 1) / 100], sorted[(count * 95 - 1) / 100],
                sorted[(count * 99 - 1) / 100], sorted[count - 1], peak);
        }
    }

    private final Series core = new Series();
    private final Series adapter = new Series();
    private int size, cursor, strikes;
    private long windows;

    boolean record(long coreNanos, long adapterNanos) {
        core.add(cursor, coreNanos);
        adapter.add(cursor, adapterNanos);
        size = Math.min(WINDOW, size + 1);
        if (++cursor == WINDOW) {
            cursor = 0;
            windows++;
            boolean slowCore = core.finish();
            boolean slowAdapter = adapter.finish();
            strikes = slowCore || slowAdapter ? strikes + 1 : 0;
        }
        return strikes >= MAX_BREACHES;
    }

    Snapshot snapshot() {
        return new Snapshot(size, windows, strikes, core.summary(size), adapter.summary(size));
    }
}
