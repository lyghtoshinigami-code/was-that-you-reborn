package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Decides which scripted appearance of the persistent Other is allowed, never how it behaves.
 * Days are unlock windows: a scene happens only when the world supports it, and the
 * first clear sighting is reserved for day 3. The Other keeps existing and working when
 * a scene is deferred, so a deferral costs it nothing.
 *
 * <p>Pure Java; the caller reads the world into a {@link Context}.
 */
final class OtherSceneDirector {
    enum Scene {
        /** Day 1+: a tool mark, a placed torch, a chopped tree. No sighting. */
        TRACE(1, false),
        /** Day 2+: a brief figure at the edge of vision. Never a clear look. */
        GLIMPSE(2, false),
        /** Day 3+: partly hidden behind a tree, around 40 blocks. */
        TREE_PEEK(3, true),
        /** Day 5+: across a fence, watching the player's animals. */
        FENCE_WATCH(5, true),
        /** Day 7+: repeating something the Other really witnessed. */
        IMITATION(7, true),
        /** Day 10+: inside the player's house, when it knows an entrance and the owner is away. */
        HOUSE_ENTRY(10, true),
        /** Day 12+: extension point for the next phase. Never chosen without a registered handler. */
        EXPERIMENT(12, true);

        final int unlockDay;
        /** A clear, deliberate look at the entity. */
        final boolean clearSighting;
        Scene(int unlockDay, boolean clearSighting) { this.unlockDay = unlockDay; this.clearSighting = clearSighting; }
    }

    record Context(long day, boolean pursuerSceneActive, boolean sceneBodyBusyWithDanger,
                   boolean playerHasFencedAnimals, boolean witnessedImitableHabit,
                   boolean knowsPlayerHome, boolean usableEntrance, boolean playerAwayFromHome,
                   boolean experimentHandlerRegistered) {}

    sealed interface Decision permits Run, Defer, Nothing {}
    record Run(Scene scene) implements Decision {}
    record Defer(String reason) implements Decision {}
    record Nothing(String reason) implements Decision {}

    static final int MIN_INTERVAL_TICKS = 2400;
    static final int SAME_SCENE_COOLDOWN_TICKS = 9600;

    private final EnumMap<Scene, Long> lastRun = new EnumMap<>(Scene.class);
    private Scene previous;
    private long lastAnyScene = Long.MIN_VALUE / 2;
    private final Set<UUID> homeDiscoveryAwarded = new HashSet<>();

    /** The persistent body may exist from day 2: its work is real, its reveal is not. */
    static boolean bodyMayMaterialize(long day) { return day >= 2; }

    static boolean unlocked(Scene scene, long day) { return day >= scene.unlockDay; }

    /** No clear sighting before day 3, regardless of what the Other happens to be doing. */
    static boolean clearSightingAllowed(long day) { return day >= 3; }

    List<Scene> eligible(Context c) {
        var out = new ArrayList<Scene>();
        for (var s : Scene.values()) if (eligibleScene(s, c)) out.add(s);
        return out;
    }

    private static boolean eligibleScene(Scene s, Context c) {
        if (!unlocked(s, c.day())) return false;
        if (s.clearSighting && !clearSightingAllowed(c.day())) return false;
        return switch (s) {
            case TRACE, GLIMPSE, TREE_PEEK -> true;
            case FENCE_WATCH -> c.playerHasFencedAnimals();
            case IMITATION -> c.witnessedImitableHabit();
            case HOUSE_ENTRY -> c.knowsPlayerHome() && c.usableEntrance() && c.playerAwayFromHome();
            case EXPERIMENT -> c.experimentHandlerRegistered();
        };
    }

    /**
     * @param now  game time in ticks
     * @param roll 0..1 random number, injected so the decision is reproducible
     */
    Decision next(Context c, long now, double roll) {
        if (c.pursuerSceneActive()) return new Defer("pursuer_scene");
        if (c.sceneBodyBusyWithDanger()) return new Defer("other_in_danger");
        if (now - lastAnyScene < MIN_INTERVAL_TICKS) return new Nothing("interval");
        var pool = new ArrayList<Scene>();
        for (var s : eligible(c)) {
            Long last = lastRun.get(s);
            if (last != null && now - last < SAME_SCENE_COOLDOWN_TICKS) continue;
            pool.add(s);
        }
        // Do not repeat the previous scene back to back while something else is available.
        if (pool.size() > 1) pool.remove(previous);
        if (pool.isEmpty()) return new Nothing("no_eligible_scene");
        // Newer unlocks are favoured: they are what the day was reserved for.
        double total = 0;
        for (var s : pool) total += weight(s, c.day());
        double pick = Math.max(0, Math.min(0.999999, roll)) * total;
        for (var s : pool) {
            pick -= weight(s, c.day());
            if (pick < 0) return new Run(s);
        }
        return new Run(pool.getLast());
    }

    private static double weight(Scene s, long day) {
        long age = Math.max(0, day - s.unlockDay);
        return age <= 1 ? 3.0 : age <= 3 ? 2.0 : 1.0;
    }

    /** The caller started the scene. */
    void started(Scene scene, long now) {
        lastRun.put(scene, now);
        previous = scene;
        lastAnyScene = now;
    }

    /**
     * The player has actually found the Other inside their own house. Returns true exactly once per
     * player: that is the moment for the "O Bom Filho à Casa Torna" achievement. Earlier
     * secret entries never call this.
     */
    boolean discoveredInsideHome(UUID player) { return homeDiscoveryAwarded.add(player); }

    boolean homeDiscoveryAwarded(UUID player) { return homeDiscoveryAwarded.contains(player); }

    // --- persistence (small: one line per fact) ---
    String encode() {
        var sb = new StringBuilder();
        for (var e : lastRun.entrySet()) sb.append("run ").append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        if (previous != null) sb.append("prev ").append(previous).append('\n');
        sb.append("any ").append(lastAnyScene).append('\n');
        for (var id : homeDiscoveryAwarded) sb.append("home ").append(id).append('\n');
        return sb.toString();
    }

    static OtherSceneDirector decode(String text) {
        var d = new OtherSceneDirector();
        if (text == null) return d;
        for (var line : text.split("\n")) {
            var f = line.trim().split(" ");
            try {
                switch (f[0]) {
                    case "run" -> d.lastRun.put(Scene.valueOf(f[1]), Long.parseLong(f[2]));
                    case "prev" -> d.previous = Scene.valueOf(f[1]);
                    case "any" -> d.lastAnyScene = Long.parseLong(f[1]);
                    case "home" -> d.homeDiscoveryAwarded.add(UUID.fromString(f[1]));
                    default -> { }
                }
            } catch (RuntimeException ignored) {
                // damaged line: skip it
            }
        }
        return d;
    }

    String status() {
        return "previous=" + previous + " lastAny=" + lastAnyScene + " homeDiscoveries=" + homeDiscoveryAwarded.size();
    }
}
