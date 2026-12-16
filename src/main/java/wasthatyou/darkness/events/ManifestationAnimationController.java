package wasthatyou.darkness.events;
import software.bernie.geckolib.animation.AnimationController;

/** Seek the authored clip to server age rather than the time the client first saw it. */
final class ManifestationAnimationController extends AnimationController<ListeningEntity> {
    ManifestationAnimationController(ListeningEntity mob,AnimationStateHandler<ListeningEntity> handler){
        super(mob,"presence",3,handler);
    }
    @Override protected double adjustTick(double tick){
        double local=super.adjustTick(tick);
        if(animatable.v10Manifesting()&&getAnimationState()==State.RUNNING
            &&getCurrentAnimation()!=null
            &&"animation.pursuer.manifestation".equals(getCurrentAnimation().animation().name()))
            return Math.min(149.999,animatable.manifestationAge());
        return local;
    }
}
