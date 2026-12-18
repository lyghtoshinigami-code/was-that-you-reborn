package wasthatyou.darkness.events;

import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/** The presence controller owns the clip clock. No movement or synced state is written here. */
public final class PursuerMobilityController extends AnimationController<ListeningEntity> {
    private static final RawAnimation STUMBLE = clip("stumble");
    private static final RawAnimation TURN = clip("predatory_turn");
    private static final RawAnimation STOP = clip("sudden_stop");
    private static final RawAnimation START = clip("sprint_start");
    private static final String[] IDLE_NAMES={"idle_restless","idle_teeth_chatter","idle_broken_neck","idle_feral_rest","idle_unnatural_stillness","idle_body_adjustment","idle_curiosity","idle_uneasy","idle_stand_tall"};
    private static final RawAnimation[] IDLE_VARIANTS=java.util.Arrays.stream(IDLE_NAMES).map(name->RawAnimation.begin().thenLoop("animation.pursuer."+name)).toArray(RawAnimation[]::new);
    private static final RawAnimation[] DEMO = {STUMBLE, TURN, STOP};
    private double clipTick;
    private int lastTick = -100, lastMotion, turnStart, cooldown, demoIndex;
    private int lastFastTick = -10000;
    private float yaw;
    private double peak;
    private boolean grounded, demo;
    private RawAnimation active;
    private int lastIdleTick=-100,idleUntil,idleIndex;
    private RawAnimation activeIdle;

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

    /** Stable idle choice for each complete authored loop; no switching on render frames. */
    RawAnimation idle(ListeningEntity mob,RawAnimation base){
        int now=mob.tickCount;
        if(activeIdle==null||now-lastIdleTick>3||now<lastIdleTick){
            activeIdle=base;idleUntil=now+60;
        }else if(now>=idleUntil){
            int index=Math.floorMod(mob.getId()+idleIndex++,IDLE_NAMES.length);
            if(index==IDLE_NAMES.length-1&&!mob.level().noCollision(mob,mob.getBoundingBox().expandTowards(0,.8,0)))index=0;
            activeIdle=IDLE_VARIANTS[index];idleUntil=now+PursuerAnimationCatalog.ticks(PursuerAnimationCatalog.id(IDLE_NAMES[index]));
        }
        lastIdleTick=now;return activeIdle;
    }

    // Only considered after priority poses; a new movement state reclaims the clip.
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
        if (active == START && motion != 2) active = null;
        if ((motion > 0 && mob.stalking()) || !ground) {
            active = null;
        } else if (motion == 2) {
            if (active != START) {
                active = null;
                if (PursuerV9Assets.fullAnimations() && lastMotion != 2 && grounded && now >= cooldown) {
                    active = START;
                    cooldown = now + 21;
                }
            }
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
