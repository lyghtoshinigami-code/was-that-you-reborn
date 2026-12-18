package wasthatyou.darkness.events;

import java.util.List;

/**
 * Where the Other may appear, and when it may be moved without anyone seeing it happen.
 * Geometry only. Line of sight comes from the caller's raycast through {@link Sight}.
 *
 * <p>Exposure is deliberately pessimistic: a player can turn around, use a third-person camera
 * or be one of several viewers, so a point behind the viewer is still "exposed" when it is close.
 */
final class OtherConcealment {
    private OtherConcealment() {}

    record Viewer(double x, double y, double z, double lookX, double lookY, double lookZ) {}
    record Site(double x, double y, double z) {}

    @FunctionalInterface interface Sight { boolean clear(Viewer viewer, Site site); }

    /** Within this radius a viewer can spin around or flip the camera and catch the spot. */
    static final double TURN_RADIUS = 10;
    /** Half-angle cosine of the "could be in view soon" cone: about 110 degrees either side. */
    static final double WIDE_CONE_COS = -0.34;
    static final double MAX_RELEVANT_DISTANCE = 128;

    static boolean exposed(Viewer v, Site s, Sight sight) {
        double dx = s.x() - v.x(), dy = s.y() - v.y(), dz = s.z() - v.z();
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > MAX_RELEVANT_DISTANCE) return false;
        if (!sight.clear(v, s)) return false;
        if (d <= TURN_RADIUS) return true;
        double ll = Math.sqrt(v.lookX() * v.lookX() + v.lookY() * v.lookY() + v.lookZ() * v.lookZ());
        if (ll < 1e-6) return true;
        double dot = (dx * v.lookX() + dy * v.lookY() + dz * v.lookZ()) / (d * ll);
        return dot >= WIDE_CONE_COS;
    }

    static boolean hiddenFromAll(List<Viewer> viewers, Site s, Sight sight) {
        for (var v : viewers) if (exposed(v, s, sight)) return false;
        return true;
    }

    /** First hidden candidate, or -1: the caller must then wait rather than show the entity appearing. */
    static int pickHidden(List<Site> candidates, List<Viewer> viewers, Sight sight) {
        for (int i = 0; i < candidates.size(); i++) if (hiddenFromAll(viewers, candidates.get(i), sight)) return i;
        return -1;
    }

    /** A site is a usable spawn only if every viewer is far enough, whatever they can see. */
    static boolean farEnough(List<Viewer> viewers, Site s, double minDistance) {
        for (var v : viewers) {
            double dx = s.x() - v.x(), dy = s.y() - v.y(), dz = s.z() - v.z();
            if (dx * dx + dy * dy + dz * dz < minDistance * minDistance) return false;
        }
        return true;
    }

    enum Move { STAY, WALK, HIDDEN_RELOCATE }

    /** Walk when walking can recover the gap; relocate unseen only after a real separation. */
    static final double WALK_RANGE = 64;
    static final double RELOCATE_RANGE = 96;
    static final int RELOCATE_AFTER_SEPARATED_TICKS = 1200;
    static final int RELOCATE_COOLDOWN_TICKS = 1200;

    /**
     * @param distance              distance to the nearest relevant player
     * @param separatedTicks        how long the Other has been out of the player's region
     * @param ticksSinceRelocation  time since the last hidden relocation
     * @param walkPathExists        a real path to the player's region exists
     * @param playerSeesCurrentSpot someone currently sees the Other: never relocate then
     */
    static Move proximityMove(double distance, int separatedTicks, int ticksSinceRelocation,
                              boolean walkPathExists, boolean playerSeesCurrentSpot) {
        if (distance <= 48) return Move.STAY;
        if (walkPathExists && distance <= WALK_RANGE) return Move.WALK;
        if (playerSeesCurrentSpot || ticksSinceRelocation < RELOCATE_COOLDOWN_TICKS) return walkPathExists ? Move.WALK : Move.STAY;
        if (distance >= RELOCATE_RANGE || separatedTicks >= RELOCATE_AFTER_SEPARATED_TICKS) return Move.HIDDEN_RELOCATE;
        return walkPathExists ? Move.WALK : Move.STAY;
    }

    /**
     * Reaction when the player looks straight at the Other. Not an instant vanish: it holds
     * a beat, then breaks line of sight on foot. {@code roll} is 0..1.
     */
    static int gazeReactionTicks(double roll, boolean hasCover) {
        int base = hasCover ? 12 : 30;
        return base + (int) Math.round(Math.max(0, Math.min(1, roll)) * 40);
    }
}
