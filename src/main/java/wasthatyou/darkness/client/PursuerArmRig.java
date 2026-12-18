package wasthatyou.darkness.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;

/** GeckoLib pivots are absolute model pixels. Matrices below map baked vertices (blocks) to world. */
final class PursuerArmRig {
    final GeoBone upper, forearm, hand;
    final List<GeoBone> chain = new ArrayList<>();
    final List<GeoBone> fingers = new ArrayList<>();
    final Map<GeoBone, List<List<Vector3d>>> geometry = new IdentityHashMap<>();
    final Vector3d center = new Vector3d(), normal = new Vector3d();
    private final Map<GeoBone, Matrix4d> frames = new IdentityHashMap<>();

    PursuerArmRig(GeoBone hand) {
        this.hand = hand;
        String side = hand.getName().startsWith("left_") ? "left_" : "right_";
        for (GeoBone b = hand; b != null; b = b.getParent()) chain.addFirst(b);
        upper = named(side + "upper_arm");
        forearm = named(side + "forearm");
        if (upper == null || forearm == null || chain.indexOf(upper) >= chain.indexOf(forearm)) return;
        for (var b : chain.subList(chain.indexOf(upper), chain.size())) bake(b);
        collectFingers(hand);
        // The non-thumb knuckle fan spans the palm. Preserve its handedness for the entire clip.
        var wrist = pivot(hand);
        for (var a : hand.getChildBones()) for (var b : hand.getChildBones()) {
            if (a.getName().contains("thumb") || b.getName().contains("thumb")) continue;
            var cross = pivot(a).sub(wrist).cross(pivot(b).sub(wrist));
            if (cross.lengthSquared() > normal.lengthSquared()) normal.set(cross);
        }
        var points = geometry.get(hand);
        if (points.isEmpty()) return;
        Vector3d min = new Vector3d(Double.MAX_VALUE), max = new Vector3d(-Double.MAX_VALUE);
        for (var cube : points) for (var point : cube) {
            min.min(point);
            max.max(point);
        }
        center.set(min).lerp(max, .5);
        if (normal.lengthSquared() < 1e-10) {
            Vector3d size = max.sub(min);
            normal.setComponent(size.minComponent(), 1);
        }
        normal.normalize();
    }

    private GeoBone named(String name) {
        return chain.stream().filter(b -> b.getName().equals(name)).findFirst().orElse(null);
    }

    boolean valid() { return geometry.containsKey(hand) && !geometry.get(hand).isEmpty(); }

    private void collectFingers(GeoBone parent) {
        for (GeoBone child : parent.getChildBones()) {
            fingers.add(child);
            bake(child);
            collectFingers(child);
        }
    }

    private void bake(GeoBone bone) {
        List<List<Vector3d>> cubes = new ArrayList<>();
        for (GeoCube cube : bone.getCubes()) {
            var p = cube.pivot();
            var r = cube.rotation();
            Matrix4d m = new Matrix4d().translate(p.x/16, p.y/16, p.z/16)
                    .rotateZYX(r.z, r.y, r.x).translate(-p.x/16, -p.y/16, -p.z/16);
            List<Vector3d> vertices = new ArrayList<>(8);
            for (var quad : cube.quads()) if (quad != null) for (var v : quad.vertices()) {
                Vector3d point = m.transformPosition(new Vector3d(v.position()));
                if (!vertices.contains(point)) vertices.add(point);
            }
            if (!vertices.isEmpty()) cubes.add(vertices);
        }
        geometry.put(bone, cubes);
    }

    static Vector3d pivot(GeoBone b) {
        return new Vector3d(b.getPivotX(), b.getPivotY(), b.getPivotZ()).div(16);
    }

    static Vector3d joint(GeoBone b) {
        return pivot(b).add(-b.getPosX()/16, b.getPosY()/16, b.getPosZ()/16);
    }

    private static Matrix4d transform(Matrix4d parent, GeoBone b, Quaterniond correction) {
        var matrix = new Matrix4d(parent).translate(joint(b));
        if (correction != null) matrix.rotate(correction);
        return matrix.rotateZYX(b.getRotZ(), b.getRotY(), b.getRotX())
                .scale(b.getScaleX(), b.getScaleY(), b.getScaleZ()).translate(pivot(b).negate());
    }

    private Vector3d world(GeoBone bone) { return frames.get(bone).transformPosition(pivot(bone)); }

    GroundContactArm.Pose read(Matrix4d model, Vector3d face) {
        Matrix4d matrix = model;
        frames.put(null, model);
        for (var bone : chain) {
            // Nonuniform scaling above a joint would shear the child when rotated.
            if (bone.getScaleX() <= 0 || Math.abs(bone.getScaleX()-bone.getScaleY()) > .0001
                    || Math.abs(bone.getScaleX()-bone.getScaleZ()) > .0001) return null;
            matrix = transform(matrix, bone, null);
            frames.put(bone, matrix);
        }
        var offset = new Vector3d(center).sub(pivot(hand));
        double depth = 0;
        for (var cube : geometry.get(hand)) for (var point : cube)
            depth = Math.max(depth, point.dot(face) - center.dot(face));
        offset.fma(depth + .009, face).mul(matrix.getScale(new Vector3d()).x);
        return new GroundContactArm.Pose(world(upper), world(forearm), world(hand),
                matrix.getUnnormalizedRotation(new Quaterniond()), offset, face);
    }

    private Quaterniond local(GeoBone bone, Quaterniond previous, Quaterniond current) {
        var parent = frames.get(bone.getParent()).getUnnormalizedRotation(new Quaterniond());
        return new Quaterniond(parent).invert().mul(new Quaterniond(previous).invert()).mul(current).mul(parent).normalize();
    }

    void corrections(GroundContactArm.Solution solution, GroundContactArm.Surface surface,
                     Map<GeoBone, Quaterniond> deltas) {
        deltas.put(upper, local(upper, new Quaterniond(), solution.upper()));
        deltas.put(forearm, local(forearm, solution.upper(), solution.forearm()));
        deltas.put(hand, local(hand, solution.forearm(), solution.hand()));
        // Work from proximal to distal, using the corrected parent of each phalanx.
        for (GeoBone bone : chain) {
            frames.put(bone, transform(frames.get(bone.getParent()), bone, deltas.get(bone)));
        }
        for (GeoBone finger : fingers) {
            Matrix4d parent = frames.get(finger.getParent());
            Matrix4d matrix = transform(parent, finger, null);
            Vector3d base = matrix.transformPosition(pivot(finger));
            Vector3d center = new Vector3d();
            int count = 0;
            double lowest = Double.MAX_VALUE;
            for (var cube : geometry.get(finger)) for (var point : cube) {
                var vertex = matrix.transformPosition(new Vector3d(point));
                lowest = Math.min(lowest, vertex.dot(surface.normal()) - surface.point().dot(surface.normal()));
                center.add(vertex);
                count++;
            }
            if (count == 0) {
                frames.put(finger, matrix);
                continue;
            }
            // Bend in the longitudinal plane. A corner of the mesh would bias the axis sideways.
            Vector3d direction = center.div(count).sub(base).mul(2);
            if (finger.getChildBones().size() == 1)
                direction = matrix.transformPosition(joint(finger.getChildBones().getFirst())).sub(base);
            Vector3d axis = direction.cross(surface.normal(), new Vector3d());
            double lever = axis.length();
            if (lever > .01 && lowest < .16) {
                double bend = Math.clamp((.008 - lowest) / lever, -.09, .18);
                parent.getUnnormalizedRotation(new Quaterniond()).invert().transform(axis);
                axis.normalize();
                var correction = new Quaterniond().rotationAxis(bend, axis.x, axis.y, axis.z);
                deltas.put(finger, correction);
                matrix = transform(parent, finger, correction);
            }
            frames.put(finger, matrix);
        }
    }

    /** Conservative per-cube bounds also catch the vertical riser adjacent to a stair tread. */
    boolean clear(Map<GeoBone, Quaterniond> deltas, Predicate<AABB> blocked) {
        for (var bone : chain) {
            frames.put(bone, transform(frames.get(bone.getParent()), bone, deltas.get(bone)));
            if (geometry.containsKey(bone) && overlaps(bone, blocked)) return false;
        }
        for (var bone : fingers) {
            frames.put(bone, transform(frames.get(bone.getParent()), bone, deltas.get(bone)));
            if (overlaps(bone, blocked)) return false;
        }
        return true;
    }

    private boolean overlaps(GeoBone bone, Predicate<AABB> blocked) {
        var matrix = frames.get(bone);
        var tmp = new Vector3d();
        for (var cube : geometry.get(bone)) {
            var min = new Vector3d(Double.MAX_VALUE);
            var max = new Vector3d(-Double.MAX_VALUE);
            for (var point : cube) {
                matrix.transformPosition(point, tmp);
                min.min(tmp);
                max.max(tmp);
            }
            if (blocked.test(new AABB(min.x, min.y, min.z, max.x, max.y, max.z))) return true;
        }
        return false;
    }
}
