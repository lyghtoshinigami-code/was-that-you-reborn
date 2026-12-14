package wasthatyou.darkness.events;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.*;
import wasthatyou.darkness.mixin.MobTargetSelectorAccessor;

/** Vanilla goal integration for common hostile mobs, active only for the solo body. */
final class PresenceHostileTargets {
    private PresenceHostileTargets(){}
    static void install(Entity entity){
        if(!(entity instanceof Mob mob))return;
        if(!(mob instanceof Zombie||mob instanceof AbstractSkeleton||mob instanceof Creeper||
             mob instanceof Spider||mob instanceof Witch||mob instanceof Silverfish||
             mob instanceof Endermite||mob instanceof Blaze||mob instanceof Slime))return;
        var selector=((MobTargetSelectorAccessor)mob).wty$getTargetSelector();
        if(selector.getAvailableGoals().stream().anyMatch(g->g.getGoal() instanceof SoloTarget))return;
        selector.addGoal(2,new SoloTarget(mob));
    }
    private static final class SoloTarget extends NearestAttackableTargetGoal<OtherPresenceEntity>{
        private final Mob owner;
        SoloTarget(Mob owner){
            super(owner,OtherPresenceEntity.class,10,true,false,e->e instanceof OtherPresenceEntity p&&p.playerLikeTarget());
            this.owner=owner;
        }
        @Override public boolean canUse(){
            if(ManifestationController.soloBody()==null)return false;
            if(owner instanceof Spider&&owner.level().isDay())return false;
            return super.canUse();
        }
        @Override public boolean canContinueToUse(){
            return owner.getTarget() instanceof OtherPresenceEntity p&&p.playerLikeTarget()&&super.canContinueToUse();
        }
    }
}
