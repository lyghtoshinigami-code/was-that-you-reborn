package wasthatyou.darkness.events;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/**
 * Keeps the Other's place in a multi-step objective when something interrupts it, and tells
 * "legitimately not moving" (observing, resting, waiting) apart from "stuck".
 * Pure Java; the entity feeds it one observation per decision tick.
 */
final class OtherTaskResume {
    /** A suspended objective keeps its step index: resuming does not start from zero. */
    record Frame(String objective, int step, String detail, long suspendedAt) {}

    static final int MAX_DEPTH = 4;
    /** After this long the world has changed too much; resume replans but keeps the objective. */
    static final long STALE_AFTER_TICKS = 6000;

    private final ArrayDeque<Frame> suspended = new ArrayDeque<>();
    private String objective = "";
    private int step;
    private String detail = "";

    void begin(String objective, int step, String detail) {
        this.objective = objective;
        this.step = step;
        this.detail = detail == null ? "" : detail;
    }

    void advance(int newStep, String newDetail) { step = newStep; detail = newDetail == null ? "" : newDetail; }

    String objective() { return objective; }
    int step() { return step; }
    boolean active() { return !objective.isEmpty(); }
    int depth() { return suspended.size(); }

    /** A threat or higher-priority need takes over. The current objective is parked, not dropped. */
    void interrupt(long now) {
        if (!active()) return;
        suspended.push(new Frame(objective, step, detail, now));
        while (suspended.size() > MAX_DEPTH) suspended.removeLast();
        objective = "";
        step = 0;
        detail = "";
    }

    record Resumed(Frame frame, boolean stale) {}

    /** The threat is gone. Returns the parked objective; {@code stale} asks the planner to re-verify it. */
    Resumed resume(long now) {
        if (suspended.isEmpty()) return null;
        var f = suspended.pop();
        boolean stale = now - f.suspendedAt() > STALE_AFTER_TICKS;
        objective = f.objective();
        step = stale ? Math.max(0, f.step() - 1) : f.step();
        detail = f.detail();
        return new Resumed(f, stale);
    }

    void clear() { suspended.clear(); objective = ""; step = 0; detail = ""; }

    // ---------------------------------------------------------------------------------------

    enum Activity { WORKING, OBSERVING, RESTING, WAITING }
    enum Cause { NONE, MISSING_TOOL, MISSING_MATERIAL, NO_PATH, TERRAIN_BLOCK, REPEATED_ACTION, WAIT_TIMEOUT }
    enum Approach { NONE, ACQUIRE_TOOL, GATHER_MATERIAL, REROUTE, DIG_OR_BRIDGE, CHANGE_TARGET, RETURN_TO_KNOWN_PLACE }

    record Observation(long tick, Activity activity, String action, long progressSignature,
                       double distanceToTarget, boolean pathExists, boolean hasTool, boolean hasMaterial) {}
    record Verdict(boolean stuck, Cause cause, Approach approach, boolean abandonTemporarily, String reason) {
        static final Verdict FINE = new Verdict(false, Cause.NONE, Approach.NONE, false, "ok");
    }

    static final int STUCK_AFTER_TICKS = 240;
    static final int WAIT_LIMIT_TICKS = 1800;
    static final int ABANDON_COOLDOWN_TICKS = 2400;

    private String lastAction = "";
    private long lastSignature = Long.MIN_VALUE;
    private long sinceTick;
    private double bestDistance = Double.MAX_VALUE;
    private long waitingSince = -1;
    private final EnumMap<Approach, Integer> tried = new EnumMap<>(Approach.class);
    private int attemptsOnObjective;
    private final List<String> log = new ArrayList<>();
    private long abandonedUntil = -1;

    boolean abandoned(long now) { return now < abandonedUntil; }
    List<String> log() { return List.copyOf(log); }

    /** Call when the objective changes or real progress was made. */
    void progressed(long now) {
        sinceTick = now;
        attemptsOnObjective = 0;
        tried.clear();
    }

    Verdict observe(Observation o) {
        if (o.activity() != Activity.WORKING) {
            // Observing and resting are not failures. Waiting is allowed, but only for a while.
            if (o.activity() == Activity.WAITING) {
                if (waitingSince < 0) waitingSince = o.tick();
                if (o.tick() - waitingSince > WAIT_LIMIT_TICKS) {
                    waitingSince = -1;
                    return conclude(o, Cause.WAIT_TIMEOUT, Approach.CHANGE_TARGET, "waited_too_long");
                }
            } else waitingSince = -1;
            sinceTick = o.tick();
            lastAction = "";
            return Verdict.FINE;
        }
        waitingSince = -1;
        boolean sameAction = o.action().equals(lastAction);
        boolean progress = o.progressSignature() != lastSignature || o.distanceToTarget() < bestDistance - 0.75;
        if (!sameAction || progress) {
            bestDistance = sameAction ? Math.min(bestDistance, o.distanceToTarget()) : o.distanceToTarget();
            lastAction = o.action();
            lastSignature = o.progressSignature();
            sinceTick = o.tick();
            return Verdict.FINE;
        }
        if (o.tick() - sinceTick < STUCK_AFTER_TICKS) return Verdict.FINE;
        return diagnose(o);
    }

    private Verdict diagnose(Observation o) {
        Cause cause;
        Approach first;
        if (!o.hasTool()) { cause = Cause.MISSING_TOOL; first = Approach.ACQUIRE_TOOL; }
        else if (!o.hasMaterial()) { cause = Cause.MISSING_MATERIAL; first = Approach.GATHER_MATERIAL; }
        else if (!o.pathExists()) { cause = Cause.NO_PATH; first = Approach.REROUTE; }
        else if (o.distanceToTarget() >= bestDistance - 0.75 && o.distanceToTarget() > 2.5) { cause = Cause.TERRAIN_BLOCK; first = Approach.DIG_OR_BRIDGE; }
        else { cause = Cause.REPEATED_ACTION; first = Approach.CHANGE_TARGET; }
        return conclude(o, cause, first, o.action());
    }

    private Verdict conclude(Observation o, Cause cause, Approach first, String what) {
        attemptsOnObjective++;
        // Each attempt uses an approach not yet tried; the final fallback is to go somewhere known.
        Approach chosen = first;
        if (tried.containsKey(chosen)) {
            for (var a : new Approach[] {Approach.REROUTE, Approach.DIG_OR_BRIDGE, Approach.CHANGE_TARGET, Approach.RETURN_TO_KNOWN_PLACE})
                if (!tried.containsKey(a)) { chosen = a; break; }
        }
        tried.merge(chosen, 1, Integer::sum);
        boolean abandon = attemptsOnObjective >= 3;
        String reason = "stuck action=" + what + " cause=" + cause + " approach=" + chosen + " attempt=" + attemptsOnObjective
            + (abandon ? " abandon_for=" + ABANDON_COOLDOWN_TICKS : "");
        record(reason);
        if (abandon) {
            abandonedUntil = o.tick() + ABANDON_COOLDOWN_TICKS;
            progressed(o.tick());
        } else {
            sinceTick = o.tick();
            bestDistance = Double.MAX_VALUE;
        }
        return new Verdict(true, cause, chosen, abandon, reason);
    }

    private void record(String s) {
        log.add(s);
        while (log.size() > 32) log.removeFirst();
    }
}
