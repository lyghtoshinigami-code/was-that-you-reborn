package wasthatyou.darkness.client;

import org.joml.Quaterniond;
import org.joml.Vector3d;

/** World-space two-link solve. Rotations are relative to the current authored pose. */
final class GroundContactArm {
    enum State { FREE, SEEKING, PLANTED, RELEASING }
    record Surface(Vector3d point, Vector3d normal) {}
    record Pose(Vector3d shoulder, Vector3d elbow, Vector3d wrist, Quaterniond hand,
                Vector3d localPad, Vector3d localNormal) {
        double reach() { return shoulder.distance(elbow) + elbow.distance(wrist); }
        Vector3d pad() { return hand.transform(new Vector3d(localPad)).add(wrist); }
    }
    record Support(Surface surface, Quaterniond orientation) {}
    record Solution(Quaterniond upper, Quaterniond forearm, Quaterniond hand, Vector3d pole) {}

    State state = State.FREE;
    Support anchor;
    double weight;
    private Vector3d lastPole;

    static Support align(Pose pose, Surface surface) {
        Vector3d facing = pose.hand.transform(new Vector3d(pose.localNormal));
        Vector3d down = new Vector3d(surface.normal).negate();
        if (facing.dot(down) < Math.cos(Math.toRadians(65))) return null;
        return new Support(surface, new Quaterniond().rotationTo(facing, down).mul(pose.hand));
    }

    static Solution solve(Pose p, Support target, Vector3d previousPole) {
        Vector3d upper = new Vector3d(p.elbow).sub(p.shoulder);
        Vector3d lower = new Vector3d(p.wrist).sub(p.elbow);
        double a = upper.length(), b = lower.length();
        Vector3d wrist = new Vector3d(target.surface.point)
                .sub(target.orientation.transform(new Vector3d(p.localPad)));
        Vector3d axis = new Vector3d(wrist).sub(p.shoulder);
        double d = axis.length();
        if (a < 1e-4 || b < 1e-4 || d < 1e-4 || d >= a+b || d <= Math.abs(a-b)) return null;
        double flex = (d*d - a*a - b*b) / (2*a*b);
        if (flex < Math.cos(Math.toRadians(148)) || flex > Math.cos(Math.toRadians(4))) return null;

        axis.div(d);
        Vector3d rest = new Vector3d(p.wrist).sub(p.shoulder);
        if (rest.lengthSquared() < 1e-8) return null;
        rest.normalize();
        // Transport the authored bend plane onto the new shoulder-wrist axis.
        Vector3d pole = new Vector3d(upper).fma(-upper.dot(rest), rest);
        if (pole.length() < a * .025) {
            if (previousPole == null) return null;
            pole.set(previousPole).fma(-previousPole.dot(axis), axis);
            if (pole.lengthSquared() < 1e-8) return null;
        } else {
            new Quaterniond().rotationTo(rest, axis).transform(pole);
        }
        pole.normalize();
        if (previousPole != null && pole.dot(previousPole) < .25) return null;
        double x = (a*a - b*b + d*d) / (2*d);
        double y = Math.sqrt(Math.max(0, a*a - x*x));
        Vector3d u = new Vector3d(axis).mul(x).fma(y, pole);
        Vector3d v = new Vector3d(wrist).sub(p.shoulder).sub(u);
        Quaterniond arm = new Quaterniond().rotationTo(upper, u);
        Quaterniond fore = new Quaterniond().rotationTo(arm.transform(new Vector3d(lower)), v).mul(arm);
        Quaterniond hand = new Quaterniond(target.orientation).div(p.hand);
        if (!within(hand, 80) || !within(arm, 45) || !within(new Quaterniond(arm).invert().mul(fore), 65)
                || !within(new Quaterniond(fore).invert().mul(hand), 72)) return null;
        return new Solution(arm, fore, hand, pole);
    }

    private static boolean within(Quaterniond q, int degrees) {
        return Math.abs(q.w) >= Math.cos(Math.toRadians(degrees) / 2);
    }

    Solution update(Pose pose, Surface hit, boolean window, double dt) {
        if (state == State.RELEASING || !window) {
            release(dt);
            return null;
        }
        if (state == State.FREE) state = State.SEEKING;
        if (anchor != null && (hit == null || hit.point.distance(anchor.surface.point) > .002
                || hit.normal.dot(anchor.surface.normal) < .999)) {
            release(dt);
            return null;
        }
        Support candidate = anchor != null ? anchor : hit == null ? null : align(pose, hit);
        Solution solution = candidate == null ? null : solve(pose, candidate, lastPole);
        if (solution == null) {
            if (anchor != null) release(dt);
            return null;
        }
        anchor = candidate;
        lastPole = solution.pole;
        weight = Math.min(1, weight + dt / 1.8);
        if (weight == 1) state = State.PLANTED;
        return solution;
    }

    void release(double dt) {
        anchor = null;
        lastPole = null;
        weight = Math.max(0, weight - dt / 2.0);
        state = weight > 0 ? State.RELEASING : State.FREE;
    }
}
