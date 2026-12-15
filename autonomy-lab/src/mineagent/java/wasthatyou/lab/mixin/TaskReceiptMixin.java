package wasthatyou.lab.mixin;

import com.mineagent.tools.management.TaskStatusTool;
import com.mineagent.api.task.TaskState;
import com.mineagent.api.task.TaskSnapshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;

/** A queue acknowledgement is not a completed task. Log actual terminal evidence. */
@Mixin(value=TaskStatusTool.class, remap=false)
public abstract class TaskReceiptMixin {
    @Inject(method="updateTaskInfo(Ljava/util/UUID;Ljava/lang/String;Ljava/lang/String;Lcom/mineagent/api/task/TaskState;Ljava/lang/String;Ljava/lang/String;JLcom/mineagent/api/task/TaskSnapshot;)V",at=@At("RETURN"),require=1)
    private static void wty$terminal(UUID companionId,String taskId,String toolName,TaskState state,
            String message,String result,long elapsed,TaskSnapshot snapshot,CallbackInfo ci) {
        if(taskId==null||!taskId.startsWith("wty_bootstrap_"))return;
        if(state!=TaskState.SUCCESS&&state!=TaskState.FAILED&&state!=TaskState.CANCELLED)return;
        System.out.println("[WTY LAB] TERMINAL task="+taskId+" tool="+toolName+" state="+state+
            " ticks="+elapsed+" message="+message+
            (snapshot==null?"":" stage="+snapshot.stage()+" units="+snapshot.completedUnits()+"/"+snapshot.totalUnits()+
            " blocker="+snapshot.blockedReason()+" evidence="+snapshot.evidence()));
    }
}
