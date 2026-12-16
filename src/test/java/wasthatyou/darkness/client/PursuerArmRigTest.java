package wasthatyou.darkness.client;

import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.animation.keyframe.KeyframeStack;
import software.bernie.geckolib.cache.object.*;
import software.bernie.geckolib.loading.math.MathValue;
import software.bernie.geckolib.loading.math.value.Constant;
import static org.junit.jupiter.api.Assertions.*;

class PursuerArmRigTest {
    private static GeoBone bone(GeoBone parent, String name, float x, float y, float z) {
        GeoBone b = new GeoBone(parent, name, false, 0d, false, false);
        b.updatePivot(x, y, z);
        b.saveInitialSnapshot();
        if (parent != null) parent.getChildBones().add(b);
        return b;
    }

    private static void box(GeoBone bone, double x, double y, double z, double width, double height, double length) {
        var vertices = new GeoVertex[8];
        for (int i=0; i<8; i++) vertices[i] = new GeoVertex(x+(i%2)*width,y+(i/2%2)*height,z+(i/4)*length);
        var quad = new GeoQuad(vertices, null, null);
        bone.getCubes().add(new GeoCube(new GeoQuad[]{quad}, Vec3.ZERO, Vec3.ZERO,
                new Vec3(width,height,length), 0, false));
    }

    private static PursuerArmRig arm() {
        var root = bone(null,"root",0,0,0);
        var upper = bone(root,"left_upper_arm",0,30,0);
        var lower = bone(upper,"left_forearm",9,17,0);
        var hand = bone(lower,"left_hand",0,4,0);
        box(hand,-.1,.18,0,.2,.14,.25);
        for (int side : new int[]{-1,1}) {
            var finger = bone(hand,"digit"+side,side,4,4);
            box(finger,side/16d,.2,.25,.03,.08,.15);
        }
        return new PursuerArmRig(hand);
    }

    @Test void pivotCorrectionsMatchActualWorldPoseAndDoNotAccumulate() {
        var rig = arm();
        var root = rig.chain.getFirst();
        root.updatePosition(1,2,3);
        root.setRotY(.43f);
        rig.forearm.setRotY(.1f);
        rig.hand.setRotX(.2f);
        var model = new Matrix4d().translation(2_000_000,80,100).rotateY(-.7).scale(.8);
        var normal = new Vector3d(0,-1,0);
        var deltas = new IdentityHashMap<GeoBone, Quaterniond>();
        for (int frame=0; frame<10; frame++) {
            var pose = rig.read(model, normal);
            assertEquals(.8 * Math.hypot(9,13)/16, pose.shoulder().distance(pose.elbow()), 1e-8);
            var point = pose.pad().add(.04,-.08,0);
            var hit = new GroundContactArm.Surface(point, new Vector3d(0,1,0));
            var support = GroundContactArm.align(pose, hit);
            var solved = GroundContactArm.solve(pose, support, null);
            assertNotNull(solved);
            rig.corrections(solved, hit, deltas);
            assertEquals(5, deltas.size());
            for (var finger : rig.fingers) assertTrue(deltas.get(finger).angle() < .181);
            assertTrue(rig.clear(deltas, bounds -> bounds.minY < point.y));
            var riser = new AABB(point.x-.1,point.y,point.z-.1,point.x+.1,point.y+.5,point.z+.1);
            assertFalse(rig.clear(deltas, riser::intersects));

            // Independently compose the renderer's around-pivot delta before each original bone.
            var rendered = new Matrix4d(model);
            for (var b : rig.chain) {
                var pivot = PursuerArmRig.pivot(b);
                var delta = deltas.get(b);
                if (delta != null) rendered.translate(PursuerArmRig.joint(b)).rotate(delta)
                        .translate(PursuerArmRig.joint(b).negate());
                rendered.translate(-b.getPosX()/16, b.getPosY()/16, b.getPosZ()/16)
                        .translate(pivot).rotateZYX(b.getRotZ(),b.getRotY(),b.getRotX()).translate(pivot.negate());
            }
            var pad = new Vector3d(pose.localPad()).div(.8).add(PursuerArmRig.pivot(rig.hand));
            assertEquals(0, rendered.transformPosition(pad).distance(point), 1e-7);
            assertEquals(.2f, rig.hand.getRotX());
        }
    }

    private static Keyframe<MathValue> key(double duration, double a, double b) {
        return new Keyframe<>(duration,new Constant(a),new Constant(b));
    }

    @Test void windowsFollowLoadedKeyTimesAndExcludeLocomotion() {
        var rig = arm();
        for (String name : List.of("stumble","predatory_turn","sudden_stop")) {
            for (int low : new int[]{5,14}) {
                var flat = List.of(key(20,0,0));
                var drop = List.of(key(low,8,0),key(20-low,0,8));
                var track = new BoneAnimation("root", new KeyframeStack<>(),
                        new KeyframeStack<>(flat,drop,flat), new KeyframeStack<>());
                var clip = new Animation("animation.pursuer."+name,20,null,new BoneAnimation[]{track},null);
                assertTrue(PursuerContactWindow.supported(clip.name()));
                var w = PursuerContactWindow.measure(clip,rig.chain,rig.center,rig.normal);
                assertNotNull(w);
                assertTrue(w.contains(low));
                assertFalse(w.contains(19));
                assertFalse(w.contains(low == 5 ? 14 : 5));
                assertEquals(-1, w.normal().y, 1e-9);
            }
        }
        for (String name : List.of("run","sprint_start","feral_sprint","feral_mobility","idle","attack_swipe"))
            assertFalse(PursuerContactWindow.supported("animation.pursuer."+name));
    }
}
