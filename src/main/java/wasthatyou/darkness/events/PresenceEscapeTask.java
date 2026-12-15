package wasthatyou.darkness.events;

import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.automaton.api.pathing.goals.GoalBlock;
import net.minecraft.core.BlockPos;

/** A bounded exact escape goal. No nested TimeoutWanderTask that can dig a new hole. */
final class PresenceEscapeTask extends Task {
    private final BlockPos goal;
    private boolean submitted;
    PresenceEscapeTask(BlockPos goal){this.goal=goal.immutable();}
    @Override protected void onStart(){
        submitted=false;
        controller.getBaritone().getPathingBehavior().forceCancel();
        controller.getBaritone().getInputOverrideHandler().clearAllKeys();
    }
    @Override protected Task onTick(){
        var process=controller.getBaritone().getCustomGoalProcess();
        if(!submitted){
            process.setGoalAndPath(new GoalBlock(goal));submitted=true;
        }
        return null;
    }
    @Override public boolean isFinished(){
        return controller!=null&&controller.getEntity().blockPosition().equals(goal);
    }
    @Override protected void onStop(Task interruptTask){
        controller.getBaritone().getPathingBehavior().forceCancel();
        controller.getBaritone().getInputOverrideHandler().clearAllKeys();
    }
    @Override protected boolean isEqual(Task other){return other instanceof PresenceEscapeTask t&&goal.equals(t.goal);}
    @Override protected String toDebugString(){return "WTY escape to "+goal;}
}
