package wasthatyou.darkness.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.EasingType;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.animation.keyframe.KeyframeStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.math.MathValue;

/** Sample the installed clip once per arm. GeckoLib stores lengths in ticks, rotations in radians. */
record PursuerContactWindow(double start, double end, Vector3d normal) {
    static boolean supported(String name) {
        return switch (name) {
            case "animation.pursuer.stumble", "animation.pursuer.predatory_turn",
                    "animation.pursuer.sudden_stop" -> true;
            default -> false;
        };
    }

    boolean contains(double tick) { return tick >= start && tick < end; }

    static PursuerContactWindow measure(Animation clip, List<GeoBone> chain, Vector3d center, Vector3d normal) {
        // Refuse malformed/infinite resources before building the half-tick sample grid.
        if (!(clip.length() > 2 && clip.length() <= 200)) return null;
        var tracks = new HashMap<String, BoneAnimation>();
        for (var track : clip.boneAnimations()) tracks.put(track.boneName(), track);
        var times = new TreeSet<Double>();
        times.add(0d);
        times.add(clip.length());
        for (var bone : chain) {
            var track = tracks.get(bone.getName());
            if (track == null) continue;
            for (var stack : List.of(track.rotationKeyFrames(), track.positionKeyFrames(), track.scaleKeyFrames())) {
                for (var axis : List.of(stack.xKeyframes(), stack.yKeyframes(), stack.zKeyframes())) {
                    double time = 0;
                    for (var frame : axis) {
                        // Dynamic Molang does not define a repeatable contact window.
                        if (frame.startValue().isMutable() || frame.endValue().isMutable()) return null;
                        time += frame.length();
                        if (time > 0 && time < clip.length()) times.add(time);
                    }
                }
            }
        }
        if (times.size() <= 2) return null;
        // Include eased extrema between authored keys.
        for (double t = .5; t < clip.length(); t += .5) times.add(t);
        var ticks = times.toArray(Double[]::new);
        double[] heights = new double[ticks.length];
        int low = 0;
        double high = -Double.MAX_VALUE;
        Vector3d face = new Vector3d(normal);
        for (int i = 0; i < ticks.length; i++) {
            var matrix = sample(chain, tracks, ticks[i]);
            heights[i] = matrix.transformPosition(new Vector3d(center)).y;
            high = Math.max(high, heights[i]);
            if (heights[i] <= heights[low]) {
                low = i;
                face.set(normal);
                if (matrix.transformDirection(new Vector3d(normal)).y > 0) face.negate();
            }
        }
        double range = high - heights[low];
        if (range < .03) return null;
        double threshold = heights[low] + Math.min(.42, range * .32);
        int first = low, last = low;
        while (first > 0 && heights[first] <= threshold) first--;
        while (last+1 < ticks.length && heights[last] <= threshold) last++;
        double start = Math.max(0, ticks[first] - 1);
        double end = Math.min(clip.length() - 2, ticks[last]);
        return start < end ? new PursuerContactWindow(start, end, face) : null;
    }

    private static Matrix4d sample(List<GeoBone> chain, Map<String, BoneAnimation> tracks, double tick) {
        Matrix4d matrix = new Matrix4d();
        for (GeoBone bone : chain) {
            var initial = bone.getInitialSnapshot();
            var track = tracks.get(bone.getName());
            Vector3d pos = new Vector3d(initial.getOffsetX(), initial.getOffsetY(), initial.getOffsetZ());
            Vector3d scale = new Vector3d(initial.getScaleX(), initial.getScaleY(), initial.getScaleZ());
            Vector3d rot = new Vector3d(initial.getRotX(), initial.getRotY(), initial.getRotZ());
            if (track != null) {
                read(track.positionKeyFrames(), tick, pos);
                read(track.scaleKeyFrames(), tick, scale);
                rot.add(read(track.rotationKeyFrames(), tick, new Vector3d()));
            }
            var pivot = PursuerArmRig.pivot(bone);
            matrix.translate(-pos.x/16, pos.y/16, pos.z/16).translate(pivot)
                    .rotateZYX(rot.z, rot.y, rot.x).scale(scale).translate(pivot.negate());
        }
        return matrix;
    }

    private static Vector3d read(KeyframeStack<Keyframe<MathValue>> keys, double tick, Vector3d value) {
        if (!keys.xKeyframes().isEmpty())
            value.set(at(keys.xKeyframes(), tick), at(keys.yKeyframes(), tick), at(keys.zKeyframes(), tick));
        return value;
    }

    private static double at(List<Keyframe<MathValue>> frames, double tick) {
        for (var key : frames) {
            if (tick < key.length()) {
                return EasingType.lerpWithOverride(new AnimationPoint(key, tick, key.length(),
                        key.startValue().get(), key.endValue().get()), null);
            }
            tick -= key.length();
        }
        return frames.getLast().endValue().get();
    }
}
