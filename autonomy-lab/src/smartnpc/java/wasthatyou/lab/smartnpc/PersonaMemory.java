package wasthatyou.lab.smartnpc;

/** Small bounded local memory. No invented resources or task execution. */
public final class PersonaMemory {
    public enum Activity { MINING, BUILDING, FARMING, EXPLORING }
    private final int[] scores = new int[Activity.values().length];
    private long sightings;
    private long observations;
    public void sight() { if (sightings < Long.MAX_VALUE) sightings++; }
    public void observe(Activity activity) {
        if (activity == null) return;
        if (observations < Long.MAX_VALUE) observations++;
        int i = activity.ordinal();
        scores[i] = Math.min(64, scores[i] + 2);
        for (int j = 0; j < scores.length; j++) {
            if (j != i && scores[j] > 0) scores[j]--;
        }
    }
    public Activity preference() {
        Activity best = null;
        int value = 3;
        for (Activity a : Activity.values()) {
            int score = score(a);
            if (score > value) { value = score; best = a; }
        }
        return best;
    }
    public int score(Activity a) { return scores[a.ordinal()]; }
    public long sightings() { return sightings; }
    public long observations() { return observations; }
    public void restore(long sightings, long observations, int[] values) {
        this.sightings = Math.max(0, sightings);
        this.observations = Math.max(0, observations);
        for (int i = 0; i < scores.length; i++)
            scores[i] = i < values.length ? Math.max(0, Math.min(64, values[i])) : 0;
    }
    public int[] snapshot() { return scores.clone(); }
}
