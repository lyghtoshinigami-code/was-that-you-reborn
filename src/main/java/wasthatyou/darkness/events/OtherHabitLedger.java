package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the Other has learned by watching a player, kept apart from what it can already do.
 *
 * <p>Three different facts are tracked per (player, habit, context): how often it was
 * <em>witnessed</em>, how often the Other <em>tried</em> it and how often the attempt
 * <em>worked</em>. "I saw this" and "I tried it and it worked" are never merged.
 * Callers must only call {@link #witness} for actions the Other perceived through
 * {@link OtherSenses}; the ledger itself does not know about walls.
 *
 * <p>Pure Java: no Minecraft types, so it can be unit tested and persisted as text.
 */
final class OtherHabitLedger {
    enum Stage { WITNESSED, CURIOUS, TRIED, CONFIRMED, ADOPTED }

    /** Repetitions needed before a witnessed habit becomes interesting. */
    static final int CURIOSITY_THRESHOLD = 2;
    /** Successful attempts after which the habit is part of the Other's own routine. */
    static final int ADOPTION_THRESHOLD = 3;
    static final int LIMIT = 256;
    private static final int COUNT_CAP = 10_000;

    record Key(UUID player, String kind, String context) {}
    record Habit(Key key, int seen, int tried, int worked, long firstDay, long lastDay) {
        Stage stage() {
            if (worked >= ADOPTION_THRESHOLD) return Stage.ADOPTED;
            if (worked > 0) return Stage.CONFIRMED;
            if (tried > 0) return Stage.TRIED;
            return seen >= CURIOSITY_THRESHOLD ? Stage.CURIOUS : Stage.WITNESSED;
        }
    }

    private final LinkedHashMap<Key, Habit> habits = new LinkedHashMap<>();

    int size() { return habits.size(); }

    /** The Other perceived the player doing {@code kind} in {@code context}. */
    void witness(UUID player, String kind, String context, long day) {
        var key = new Key(player, clean(kind), clean(context));
        var old = habits.remove(key);
        habits.put(key, old == null
            ? new Habit(key, 1, 0, 0, day, day)
            : new Habit(key, Math.min(COUNT_CAP, old.seen() + 1), old.tried(), old.worked(), old.firstDay(), Math.max(old.lastDay(), day)));
        while (habits.size() > LIMIT) habits.remove(habits.keySet().iterator().next());
    }

    /** The Other itself tried a habit it had witnessed. Unknown habits are ignored (nothing to try). */
    void attempted(UUID player, String kind, String context, boolean success, long day) {
        var key = new Key(player, clean(kind), clean(context));
        var old = habits.get(key);
        if (old == null) return;
        habits.put(key, new Habit(key, old.seen(), Math.min(COUNT_CAP, old.tried() + 1),
            Math.min(COUNT_CAP, old.worked() + (success ? 1 : 0)), old.firstDay(), Math.max(old.lastDay(), day)));
    }

    Habit get(UUID player, String kind, String context) {
        return habits.get(new Key(player, clean(kind), clean(context)));
    }

    Stage stage(UUID player, String kind, String context) {
        var h = get(player, kind, context);
        return h == null ? null : h.stage();
    }

    /**
     * Probability that the Other experiments with or reuses the habit when the context matches.
     * Repetition raises curiosity; a confirmed result raises it much more; a failure cools it.
     */
    static double chance(Habit h) {
        return switch (h.stage()) {
            case WITNESSED -> 0.0;
            case CURIOUS -> Math.min(0.5, 0.12 * (h.seen() - CURIOSITY_THRESHOLD + 1));
            case TRIED -> Math.max(0.03, 0.25 - 0.08 * (h.tried() - h.worked()));
            case CONFIRMED -> 0.55;
            case ADOPTED -> 0.9;
        };
    }

    boolean shouldExperiment(UUID player, String kind, String context, double roll) {
        var h = get(player, kind, context);
        return h != null && roll < chance(h);
    }

    /** Habits applicable to a context, strongest first. Only entries with a non-zero chance. */
    List<Habit> candidates(String context) {
        var wanted = clean(context);
        var out = new ArrayList<Habit>();
        for (var h : habits.values()) if (h.key().context().equals(wanted) && chance(h) > 0) out.add(h);
        out.sort(Comparator.comparingDouble(OtherHabitLedger::chance).reversed()
            .thenComparing(Comparator.comparingInt(Habit::seen).reversed()));
        return out;
    }

    /** The player the Other has watched doing this most (multiplayer attribution). */
    UUID teacher(String kind, String context) {
        UUID best = null;
        int most = 0;
        for (var h : habits.values()) {
            if (h.key().kind().equals(clean(kind)) && h.key().context().equals(clean(context)) && h.seen() > most) {
                most = h.seen();
                best = h.key().player();
            }
        }
        return best;
    }

    /** True when some player has an ADOPTED or CONFIRMED habit the scene director can stage. */
    boolean hasWitnessedHabit(UUID player, int minSeen) {
        for (var h : habits.values()) if (h.key().player().equals(player) && h.seen() >= minSeen) return true;
        return false;
    }

    /** The habit the player did most often, for a scene that repeats something the Other really saw. */
    Habit mostWitnessed(UUID player) {
        Habit best = null;
        for (var h : habits.values())
            if (h.key().player().equals(player) && (best == null || h.seen() > best.seen())) best = h;
        return best;
    }

    // --- persistence: one line per habit, tab separated, tolerant of damaged lines ---
    String encode() {
        var sb = new StringBuilder();
        for (var h : habits.values()) {
            sb.append(h.key().player()).append('\t').append(h.key().kind()).append('\t').append(h.key().context()).append('\t')
              .append(h.seen()).append('\t').append(h.tried()).append('\t').append(h.worked()).append('\t')
              .append(h.firstDay()).append('\t').append(h.lastDay()).append('\n');
        }
        return sb.toString();
    }

    static OtherHabitLedger decode(String text) {
        var ledger = new OtherHabitLedger();
        if (text == null) return ledger;
        for (var line : text.split("\n")) {
            var f = line.split("\t", -1);
            if (f.length != 8) continue;
            try {
                var key = new Key(UUID.fromString(f[0]), clean(f[1]), clean(f[2]));
                int seen = Math.max(1, Math.min(COUNT_CAP, Integer.parseInt(f[3])));
                int tried = Math.max(0, Math.min(COUNT_CAP, Integer.parseInt(f[4])));
                int worked = Math.max(0, Math.min(tried, Integer.parseInt(f[5])));
                ledger.habits.put(key, new Habit(key, seen, tried, worked, Long.parseLong(f[6]), Long.parseLong(f[7])));
            } catch (IllegalArgumentException ignored) {
                // damaged line: skip it, keep the rest
            }
        }
        while (ledger.habits.size() > LIMIT) ledger.habits.remove(ledger.habits.keySet().iterator().next());
        return ledger;
    }

    private static String clean(String s) {
        if (s == null || s.isBlank()) return "none";
        var t = s.replace('\t', '_').replace('\n', '_').replace('\r', '_').trim();
        return t.length() > 96 ? t.substring(0, 96) : t;
    }

    /** Diagnostics: strongest habits first. */
    String status() {
        var parts = new ArrayList<String>();
        habits.values().stream().sorted(Comparator.comparingInt(Habit::seen).reversed()).limit(6)
            .forEach(h -> parts.add(h.key().kind() + "@" + h.key().context() + "=" + h.stage() + "(" + h.seen() + "/" + h.tried() + "/" + h.worked() + ")"));
        return parts.toString();
    }

    Map<Key, Habit> snapshot() { return Map.copyOf(habits); }
}
