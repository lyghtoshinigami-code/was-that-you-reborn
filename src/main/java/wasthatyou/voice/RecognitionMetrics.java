package wasthatyou.voice;

import java.util.Arrays;
import java.util.Locale;

/** Aggregate session diagnostics only: never holds speech, audio, names or positions.
 * Caller owns synchronization. Latencies include admission, startup and recognition. */
final class RecognitionMetrics {
    enum Outcome { ACCEPTED, EMPTY, FILTERED, FAILED }
    private final long[] accepted = new long[128];
    private final Outcome[] recent = new Outcome[128];
    private int cursor, size;
    void record(Outcome outcome,long elapsedMs) {
        recent[cursor] = outcome;
        accepted[cursor] = Math.max(0,Math.min(120000,elapsedMs));
        cursor = (cursor+1)%recent.length;
        size = Math.min(size+1,recent.length);
    }
    record Snapshot(int total,int accepted,int empty,int filtered,int failed,long p50,long p95) {}
    Snapshot snapshot() {
        int[] counts = new int[Outcome.values().length];
        long[] times = new long[size];
        int n = 0;
        for(int i=0;i<size;i++) {
            var o = recent[i];
            counts[o.ordinal()]++;
            if(o==Outcome.ACCEPTED) times[n++] = accepted[i];
        }
        Arrays.sort(times,0,n);
        return new Snapshot(size,counts[0],counts[1],counts[2],counts[3],
                percentile(times,n,0.50),percentile(times,n,0.95));
    }
    private static long percentile(long[] times,int n,double fraction) {
        return n==0 ? -1 : times[(int)Math.ceil(fraction*n)-1];
    }
    String summary() {
        var s=snapshot();
        return String.format(Locale.ROOT,"n=%d | aceitos=%d | vazios=%d | filtrados=%d | falhas=%d | p50=%s | p95=%s",
                s.total(),s.accepted(),s.empty(),s.filtered(),s.failed(),display(s.p50()),display(s.p95()));
    }
    private static String display(long ms) { return ms<0 ? "n/d" : ms+" ms"; }
    void clear() { Arrays.fill(recent,null); Arrays.fill(accepted,0); cursor=size=0; }
}
