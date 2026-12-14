package wasthatyou.darkness.events;

import java.util.List;
import java.util.concurrent.TimeUnit;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.*;

/** Opt-in smoke test for a local instance. No game, account or player data. */
public final class PresenceLiveProbe {
    public static void main(String[] args) throws Exception {
        var plan=new PresenceProgression.Plan(PresenceStrategy.Objective.IRON_TOOLS,List.of(ORE,REFINE,IRON_PICK));
        var stock=new PresenceStrategy.Stock(2,1,0,24,0,0,9,2,4,3,8);
        var observation=new PresenceAdvisor.Context(plan,stock,1,18,15,105,20,true,false,1,1,
            "cautious",List.of(new PresenceAdvisor.Outcome(ORE,PresenceExperience.Result.STALLED,0)),List.of(STAIR,TRAIL));
        long start=System.nanoTime();
        var answer=PresenceAdvisor.local(observation,"STAIR_no_longer_feasible").get(35,TimeUnit.SECONDS);
        System.out.println("Proposal "+answer+" elapsed_ms="+(System.nanoTime()-start)/1_000_000);
        if(!answer.rejection().isEmpty())throw new AssertionError(answer);
    }
}
