package wasthatyou.darkness.client;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static wasthatyou.darkness.client.GroundContactArm.*;

class GroundContactArmTest {
    private static final Vector3d DOWN = new Vector3d(0,-1,0);
    private static final Surface FLOOR = new Surface(new Vector3d(0,0,.1), new Vector3d(0,1,0));

    private static Pose pose(double dx, double yaw) {
        var q = new Quaterniond().rotationY(yaw);
        return new Pose(new Vector3d(dx,1.9,0), q.transform(new Vector3d(.53,1.05,0)).add(dx,0,0),
                new Vector3d(dx,.2,0), q, new Vector3d(0,-.1,.1), DOWN);
    }

    @Test void worldAnchorSurvivesMotionWithoutStretchOrTwist() {
        var arm = new GroundContactArm();
        for (int i=0; i<60; i++) {
            var p = pose(i*.002, i*.007);
            var result = arm.update(p, FLOOR, true, .25);
            assertNotNull(result);
            var a = new Vector3d(p.elbow()).sub(p.shoulder());
            var b = new Vector3d(p.wrist()).sub(p.elbow());
            var upper = result.upper().transform(new Vector3d(a));
            var fore = result.forearm().transform(new Vector3d(b));
            assertEquals(a.length(), upper.length(), 1e-9);
            assertEquals(b.length(), fore.length(), 1e-9);
            assertTrue(result.pole().x > .8);
            var hand = new Quaterniond(result.hand()).mul(p.hand());
            assertEquals(1, hand.transform(new Vector3d(p.localNormal())).dot(DOWN), 1e-9);
            var pad = new Vector3d(p.shoulder()).add(upper).add(fore).add(hand.transform(new Vector3d(p.localPad())));
            assertEquals(0, pad.distance(FLOOR.point()), 1e-9);
        }
        assertEquals(State.PLANTED, arm.state);
        assertNull(arm.update(pose(0,0), null, true, .5));
        assertEquals(State.RELEASING, arm.state);
        assertEquals(.75, arm.weight);
        arm.update(pose(0,0), null, false, 1.5);
        assertEquals(State.FREE, arm.state);
        assertEquals(0, arm.weight);
    }

    @Test void independentHandsRejectUnreachableInvertedOrSingularTargets() {
        var left = new GroundContactArm();
        var right = new GroundContactArm();
        var p = pose(0,0);
        var abyss = new Surface(new Vector3d(0,-1,.1), FLOOR.normal());
        assertNotNull(left.update(p, FLOOR, true, 2));
        assertNull(right.update(p, abyss, true, 2));
        assertEquals(State.PLANTED, left.state);
        assertEquals(State.SEEKING, right.state);
        assertNull(right.anchor);
        assertNull(align(p, new Surface(FLOOR.point(), DOWN)));
        var straight = new Pose(p.shoulder(), new Vector3d(0,1,0), new Vector3d(0,0,0), p.hand(), p.localPad(), DOWN);
        assertNull(solve(straight, align(straight, FLOOR), null));
        assertNull(left.update(pose(2,0), FLOOR, true, .2));
        assertEquals(State.RELEASING, left.state);
    }
}
