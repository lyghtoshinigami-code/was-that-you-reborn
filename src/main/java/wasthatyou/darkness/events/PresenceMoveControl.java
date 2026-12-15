package wasthatyou.darkness.events;

import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;

/** Navigation selects waypoints. Movement consumes local input, never sets yaw.
 * Vanilla collision, friction, gravity and jump control remain authoritative. */
final class PresenceMoveControl extends MoveControl {
    private final OtherPresenceEntity body;
    PresenceMoveControl(OtherPresenceEntity body){super(body);this.body=body;}
    void clearInput(){operation=Operation.WAIT;body.setZza(0);body.setXxa(0);body.setSpeed(0);}
    @Override public void tick(){
        // The external navigator supplies its own movement axes and jumping.
        if(body.externalEnabled())return;
        if(!body.trainingActive()){super.tick();return;}
        if(body.isInWater()){
            if(operation==Operation.JUMPING)operation=body.getNavigation().isDone()?Operation.WAIT:Operation.MOVE_TO;
            if(operation==Operation.MOVE_TO){
                var axes=PresenceMovementInput.project(wantedX-body.getX(),wantedZ-body.getZ(),body.getYRot());
                body.setSpeed((float)(Math.max(.8,Math.min(speedModifier,1.0))*body.getAttributeValue(Attributes.MOVEMENT_SPEED)));
                body.setZza(axes.forward());body.setXxa(axes.strafe());
                operation=Operation.WAIT;
            }else{body.setZza(0);body.setXxa(0);body.setSpeed(0);}
            body.setSprinting(false);body.setShiftKeyDown(false);
            if(body.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)||!body.getNavigation().isDone()&&wantedY>body.getY()+.15)body.getJumpControl().jump();
            return;
        }
        if(operation==Operation.JUMPING){
            if(body.onGround())operation=Operation.WAIT;
            else return; // retain horizontal input until landing
        }
        if(operation!=Operation.MOVE_TO){
            body.setZza(0);body.setXxa(0);body.setSpeed(0);
            operation=Operation.WAIT;return;
        }
        operation=Operation.WAIT;
        double dx=wantedX-body.getX(),dy=wantedY-body.getY(),dz=wantedZ-body.getZ();
        double horizontal=dx*dx+dz*dz;
        if(horizontal+dy*dy<.0025){body.setZza(0);body.setXxa(0);body.setSpeed(0);return;}
        var axes=PresenceMovementInput.project(dx,dz,body.getYRot());
        // Backward and sideways input cannot initiate sprinting.
        if(axes.forward()<.7f)body.setSprinting(false);
        float speed=(float)(Math.min(speedModifier,1.0)*body.getAttributeValue(Attributes.MOVEMENT_SPEED));
        body.setSpeed(speed);
        body.setZza(axes.forward());body.setXxa(axes.strafe());
        BlockPos pos=body.blockPosition();
        var state=body.level().getBlockState(pos);
        var shape=state.getCollisionShape(body.level(),pos);
        boolean obstacle=!shape.isEmpty()&&body.getY()<shape.max(net.minecraft.core.Direction.Axis.Y)+pos.getY()&&!state.is(BlockTags.DOORS)&&!state.is(BlockTags.FENCES);
        if((dy>body.maxUpStep()&&horizontal<Math.max(1.0,body.getBbWidth()))||obstacle){
            body.getJumpControl().jump();operation=Operation.JUMPING;
        }
    }
}
