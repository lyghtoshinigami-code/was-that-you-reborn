package wasthatyou.darkness.events;

import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/** The presence controller owns the clip clock. No movement or synced state is written here. */
public final class PursuerMobilityController extends AnimationController<ListeningEntity> {
    private static final RawAnimation STUMBLE = clip("stumble");
    private static final RawAnimation TURN = clip("predatory_turn");
    private static final RawAnimation STOP = clip("sudden_stop");
    private static final RawAnimation[] DEMO = {STUMBLE, TURN, STOP};
    private double clipTick;
    private int lastTick = -100, lastMotion, turnStart, cooldown, demoIndex;
    private int lastFastTick = -10000;
    private float yaw;
    private double peak;
    private boolean grounded, demo;
    private RawAnimation active;

    PursuerMobilityController(ListeningEntity entity, AnimationStateHandler<ListeningEntity> handler) {
        super(entity, "presence", 3, handler);
    }

    private static RawAnimation clip(String name) {
        return RawAnimation.begin().thenPlayAndHold("animation.pursuer." + name);
    }

    @Override protected double adjustTick(double tick) {
        return clipTick = super.adjustTick(tick);
    }

    public double clipTick() { return clipTick; }
    public void setPreview(boolean enabled) { demo = enabled; }

    private boolean finished() {
        return getAnimationState() != State.TRANSITIONING && getCurrentAnimation() != null
                && clipTick >= getCurrentAnimation().animation().length();
    }

    RawAnimation preview(RawAnimation idle) {
        if (!demo) return idle;
        if (getCurrentRawAnimation() == DEMO[demoIndex] && finished()) demoIndex = (demoIndex + 1) % DEMO.length;
        return DEMO[demoIndex];
    }

    // Only considered after all priority poses. A new run or stalk takes over immediately.
    RawAnimation select(ListeningEntity mob, int motion) {
        int now = mob.tickCount;
        boolean ground = mob.onGround();
        float speed = mob.motionSpeed();
        if (active != null && (getCurrentRawAnimation() != active || finished())) active = null;
        if (now - lastTick > 3 || now < lastTick) {
            active = null;
            peak = mob.getY();
            grounded = ground;
            lastMotion = motion;
            turnStart = now;
            yaw = mob.yBodyRot;
            lastFastTick = -10000;
        }
        if (ground && speed >= PursuerMotionPolicy.TURN_ENTRY_SPEED) lastFastTick = now;
        if (active == TURN && speed > PursuerMotionPolicy.TURN_PLANT_SPEED) active = null;
        if (active == STOP && motion > 0) active = null;
        if (motion == 2 || (motion > 0 && mob.stalking()) || !ground) {
            active = null;
        } else if (active == null && now >= cooldown) {
            if (!grounded && peak - mob.getY() >= 1.25) active = STUMBLE;
            else if (lastMotion == 2 && motion == 0) active = STOP;
            else if (PursuerMotionPolicy.predatoryTurn(speed, now - lastFastTick,
                    Mth.wrapDegrees(mob.yBodyRot - yaw))) active = TURN;
            if (active != null) {
                cooldown = now + 34;
                if (active == TURN) lastFastTick = -10000;
            }
        }
        if (now - turnStart >= 5 || active != null) {
            turnStart = now;
            yaw = mob.yBodyRot;
        }
        peak = ground ? mob.getY() : Math.max(peak, mob.getY());
        grounded = ground;
        lastTick = now;
        lastMotion = motion;
        return active;
    }
}
