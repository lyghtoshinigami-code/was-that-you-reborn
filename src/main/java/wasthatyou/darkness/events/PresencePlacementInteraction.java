package wasthatyou.darkness.events;

import com.player2.playerengine.automaton.api.entity.LivingEntityInteractionManager;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * PlayerEngine uses a null Player for mob interaction. Supply the real living
 * entity's orientation to vanilla placement queries only for this synchronous
 * interaction. Do not invent a Player, bypass placement rules or mutate blocks.
 */
public final class PresencePlacementInteraction extends LivingEntityInteractionManager {
    private static final ThreadLocal<OtherPresenceEntity> ACTOR=new ThreadLocal<>();
    private final OtherPresenceEntity owner;

    PresencePlacementInteraction(OtherPresenceEntity owner){
        super(owner);this.owner=owner;
    }

    @Override public InteractionResult interactBlock(LivingEntity actor,Level world,ItemStack stack,InteractionHand hand,BlockHitResult hit){
        if(actor!=owner||world!=owner.level()||world.isClientSide)
            return super.interactBlock(actor,world,stack,hand,hit);
        OtherPresenceEntity previous=ACTOR.get();
        ACTOR.set(owner);
        try{
            return super.interactBlock(actor,world,stack,hand,hit);
        }finally{
            if(previous==null)ACTOR.remove();else ACTOR.set(previous);
        }
    }

    /** Never modify normal player or dispenser contexts, even in a nested call. */
    public static OtherPresenceEntity actorFor(UseOnContext context){
        OtherPresenceEntity actor=ACTOR.get();
        if(actor==null||context.getPlayer()!=null||context.getLevel()!=actor.level())return null;
        if(context.getItemInHand()!=actor.getItemInHand(context.getHand()))return null;
        return actor;
    }

    /**
     * Upstream's anonymous UseOnContext overrides isSecondaryUseActive with a
     * recursive self-call. Replace just that player-less input context before
     * ItemStack.useOn; downstream BlockPlaceContext copies the same hit and stack.
     */
    public static UseOnContext safeContext(UseOnContext original){
        var actor=actorFor(original);
        if(actor==null)return original;
        var hit=new BlockHitResult(original.getClickLocation(),original.getClickedFace(),
            original.getClickedPos(),original.isInside());
        return new ActorUseContext(actor,original.getHand(),original.getItemInHand(),hit);
    }

    private static final class ActorUseContext extends UseOnContext {
        private final OtherPresenceEntity actor;
        ActorUseContext(OtherPresenceEntity actor,InteractionHand hand,ItemStack stack,BlockHitResult hit){
            super(actor.level(),null,hand,stack,hit);this.actor=actor;
        }
        @Override public boolean isSecondaryUseActive(){return actor.isShiftKeyDown();}
        @Override public net.minecraft.core.Direction getHorizontalDirection(){return actor.getDirection();}
        @Override public float getRotation(){return actor.getYRot();}
    }
}
