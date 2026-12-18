package wasthatyou.darkness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.cache.object.GeoBone;
import wasthatyou.darkness.events.ListeningEntity;
import wasthatyou.darkness.events.PursuerMobilityController;

/** Render-thread only. State is per entity, per hand. The shared baked bones are never written. */
final class PursuerGroundContactIK {
    private final Map<ListeningEntity, Hands> entities = new WeakHashMap<>();
    private final Map<ListeningEntity, Integer> traceTicks = new WeakHashMap<>();
    private final Map<GeoBone, Quaterniond> rotations = new IdentityHashMap<>();
    private final List<PursuerContactDebug> debug = new ArrayList<>(2);
    private PursuerMobilityController controller;
    private boolean pending;
    private Vec3 origin;

    void begin(ListeningEntity mob, long instance, float partial) {
        rotations.clear();
        debug.clear();
        pending = false;
        controller = null;
        if (!mob.v10Model()) return;
        var manager = mob.getAnimatableInstanceCache().<ListeningEntity>getManagerForId(instance);
        if (!(manager.getAnimationControllers().get("presence") instanceof PursuerMobilityController presence)) return;
        origin = mob.getPosition(partial);
        boolean near = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(origin) <= 32*32;
        presence.setPreview(near && mob.comparisonPreview() && DarknessClient.contactDebug());
        // The contact windows were calibrated for the older arm tracks. Keep the
        // new authored rig rigid unless the developer explicitly enables IK testing.
        if (mob.fullAnimationPack() && !"1".equals(System.getenv("WTY_PURSUER_CONTACT_IK"))) {
            entities.remove(mob);
            return;
        }
        if (!near || mob.traversalPose() || mob.transforming() || mob.repelling() || mob.attackPoseTicks() > 0) {
            entities.remove(mob);
            return;
        }
        controller = presence;
        pending = true;
    }

    boolean pending() { return pending; }

    void evaluate(ListeningEntity mob, PursuerModel model, Matrix4f entityTransform, Matrix4f modelTransform,
                  float partial) {
        pending = false;
        var current = controller.getCurrentAnimation();
        if (current == null || controller.getAnimationState() != AnimationController.State.RUNNING
                || !PursuerContactWindow.supported(current.animation().name())) {
            entities.remove(mob);
            traceContact(mob, current==null?"none":current.animation().name());
            return;
        }
        // Remove camera + dispatcher translation, keep native/renderer scale, body yaw and Gecko's offset.
        Matrix4d world = new Matrix4d().translation(origin.x, origin.y, origin.z)
                .mul(new Matrix4d(entityTransform).invert()).mul(new Matrix4d(modelTransform));
        var processor = model.getAnimationProcessor();
        var left = processor.getBone("left_hand");
        var right = processor.getBone("right_hand");
        var hands = entities.computeIfAbsent(mob, ignored -> new Hands());
        double time = mob.tickCount + (double)partial;
        if (time < hands.last || time - hands.last > 3 || hands.left.bone != left || hands.right.bone != right) {
            hands.left = new Hand(left);
            hands.right = new Hand(right);
            hands.last = time;
        }
        double dt = time - hands.last;
        hands.last = time;
        for (Hand hand : List.of(hands.left, hands.right))
            hand.update(mob, world, current.animation(), controller.clipTick(), dt, rotations, debug);
        traceContact(mob,current.animation().name());
    }

    private void traceContact(ListeningEntity mob,String animation){
        if(!ListeningEntity.TRACE_MOTION||mob.tickCount%5!=0||java.util.Objects.equals(traceTicks.get(mob),mob.tickCount))return;
        traceTicks.put(mob,mob.tickCount);
        System.out.printf(java.util.Locale.ROOT,"[WTY PURSUER RENDER TRACE] id=%d tick=%d animation=%s clipTick=%.2f controller=%s ikBones=%d gaze=%.1f,%.1f/%.2f%n",
            mob.getId(),mob.tickCount,animation,controller.clipTick(),controller.getAnimationState(),rotations.size(),mob.gazeYaw(),mob.gazePitch(),mob.gazeWeight());
    }

    boolean push(PoseStack stack, GeoBone bone) {
        if (rotations.isEmpty()) return false;
        Quaterniond delta = rotations.get(bone);
        if (delta == null) return false;
        var point = PursuerArmRig.joint(bone);
        stack.pushPose();
        stack.translate(point.x, point.y, point.z);
        stack.mulPose(new Quaternionf(delta));
        stack.translate(-point.x, -point.y, -point.z);
        return true;
    }

    void end(PoseStack stack, MultiBufferSource buffers) {
        controller = null;
        pending = false;
        for (var view : debug) view.draw(stack, buffers, origin);
        rotations.clear();
    }

    static GroundContactArm.Surface cast(BlockGetter level, CollisionContext context, Vec3 from, Vec3 to) {
        var result = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, context));
        if (result.getType() != HitResult.Type.BLOCK || result.isInside() || result.getDirection() != Direction.UP)
            return null;
        Vec3 p = result.getLocation();
        return new GroundContactArm.Surface(new Vector3d(p.x, p.y, p.z), new Vector3d(result.getDirection().step()));
    }

    private static final class Hands {
        Hand left = new Hand(null), right = new Hand(null);
        double last = -100;
    }

    private static final class Hand {
        final GeoBone bone;
        final PursuerArmRig rig;
        final GroundContactArm arm = new GroundContactArm();
        final Map<GeoBone, Quaterniond> target = new IdentityHashMap<>(), blended = new IdentityHashMap<>();
        final List<AABB> obstacles = new ArrayList<>();
        Animation animation;
        PursuerContactWindow window;
        GroundContactArm.Surface hit;
        int rayTick = -1, shapeTick = -1;
        Vector3d probe;
        AABB region;

        Hand(GeoBone hand) {
            bone = hand;
            rig = hand == null ? null : new PursuerArmRig(hand);
        }

        void update(ListeningEntity mob, Matrix4d world, Animation clip, double tick, double dt,
                    Map<GeoBone, Quaterniond> output, List<PursuerContactDebug> debug) {
            if (rig == null || !rig.valid()) return;
            if (animation != clip) {
                animation = clip;
                window = PursuerContactWindow.measure(clip, rig.chain, rig.center, rig.normal);
                arm.release(2);
                target.clear();
                rayTick = -1;
            }
            if (window == null) return;
            boolean active = window.contains(tick);
            if (!active && arm.state == GroundContactArm.State.FREE && !DarknessClient.contactDebug()) return;
            var pose = rig.read(world, window.normal());
            if (pose == null) {
                arm.release(2);
                return;
            }
            if (active) probe(mob, pose);
            else hit = null;
            var solution = arm.update(pose, hit, active, dt);
            if (solution != null) {
                target.clear();
                rig.corrections(solution, arm.anchor.surface(), target);
            }
            if (arm.weight > 0) {
                cacheShapes(mob, pose);
                if (clearBlend(mob, arm.weight)) {
                    output.putAll(blended);
                } else if (solution != null && arm.weight < 1 && clearBlend(mob, 1)) {
                    // A raised tread may already intersect the authored pose. Find the first
                    // clear blend instead of restarting SEEKING inside the same tread each frame.
                    double low = arm.weight, high = 1;
                    for (int i = 0; i < 4; i++) {
                        double mid = (low + high) * .5;
                        if (clearBlend(mob, mid)) high = mid;
                        else low = mid;
                    }
                    arm.weight = high;
                    if (high == 1) arm.state = GroundContactArm.State.PLANTED;
                    blend(high);
                    output.putAll(blended);
                } else {
                    arm.release(2);
                }
            }
            if (DarknessClient.contactDebug())
                debug.add(new PursuerContactDebug(clip.name().substring(clip.name().lastIndexOf('.')+1) + " " + bone.getName(),
                        pose, hit, arm.anchor,
                        solution == null ? null : solution.pole(), arm.state, tick, window));
        }

        private void blend(double weight) {
            double w = weight * weight * (3 - 2*weight);
            blended.clear();
            target.forEach((bone, delta) -> blended.put(bone, new Quaterniond().slerp(delta, w)));
        }

        private boolean clearBlend(ListeningEntity mob, double weight) {
            blend(weight);
            return rig.clear(blended, box -> blocked(mob, box));
        }

        private void probe(ListeningEntity mob, GroundContactArm.Pose pose) {
            var point = arm.anchor == null ? pose.pad() : arm.anchor.surface().point();
            if (rayTick == mob.tickCount && point.distanceSquared(probe) < .04*.04) return;
            rayTick = mob.tickCount;
            probe = point;
            hit = null;
            if (!mob.level().hasChunkAt(BlockPos.containing(point.x, point.y, point.z))) return;
            double up = arm.anchor != null ? .08 : Math.min(.75, pose.reach() * .35);
            double down = arm.anchor != null ? .08 : Math.min(.95, pose.reach() * .4);
            var from = new Vec3(point.x, point.y + up, point.z);
            var to = new Vec3(point.x, point.y - down, point.z);
            hit = cast(mob.level(), CollisionContext.of(mob), from, to);
        }

        private void cacheShapes(ListeningEntity mob, GroundContactArm.Pose pose) {
            if (shapeTick == mob.tickCount) return;
            shapeTick = mob.tickCount;
            obstacles.clear();
            var a = pose.shoulder();
            var b = pose.wrist();
            var c = pose.elbow();
            region = new AABB(a.x,a.y,a.z,b.x,b.y,b.z).minmax(new AABB(c.x,c.y,c.z,c.x,c.y,c.z)).inflate(1);
            for (var shape : mob.level().getBlockCollisions(mob, region))
                shape.forAllBoxes((x,y,z,u,v,w) -> obstacles.add(new AABB(x,y,z,u,v,w)));
        }

        private boolean blocked(ListeningEntity mob, AABB box) {
            if (!region.contains(box.minX, box.minY, box.minZ) || !region.contains(box.maxX, box.maxY, box.maxZ))
                return mob.level().getBlockCollisions(mob, box).iterator().hasNext();
            for (AABB obstacle : obstacles) if (obstacle.intersects(box)) return true;
            return false;
        }
    }
}
