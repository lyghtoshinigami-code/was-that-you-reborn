package wasthatyou.darkness.events;

import java.util.List;
import static wasthatyou.darkness.events.PresenceKnowledge.*;
import static wasthatyou.darkness.events.PresenceAdvisor.Route.*;

/** Opt-in smoke test for the production poll path. No game, account or player data. */
public final class PresenceLiveProbe {
    public static void main(String[] args) throws InterruptedException {
        var plan=new PresenceIronPlan.Plan(PresenceStrategy.Objective.IRON_TOOLS,List.of(ORE,REFINE,IRON_PICK));
        var stock=new PresenceStrategy.Stock(2,1,0,24,0,0,9,2,4,3,8);
        var observation=new PresenceAdvisor.Context(plan,stock,1,18,15,105,20,true,false,1,1,
            "cautious",List.of(new PresenceAdvisor.Outcome(ORE,PresenceExperience.Result.STALLED,0)),List.of(STAIR,TRAIL));
        var advisor=new PresenceAdvisor();
        var key=new PresenceAdvisor.Key("minecraft:overworld",0,observation);
        var expected=args.length>0?args[0]:"accepted";
        long start=System.nanoTime();
        var order=advisor.order(key,0);
        long first=(System.nanoTime()-start)/1_000;
        if(!order.equals(observation.alternatives()))throw new AssertionError("No immediate native fallback");
        // A stable synthetic context, sampled at 20 Hz. Only this standalone probe sleeps.
        int ticks=0;
        while(advisor.status().startsWith("pending")&&ticks<605){
            Thread.sleep(50);
            order=advisor.order(key,++ticks);
        }
        System.out.println("status="+advisor.status()+" routes="+order+" first_us="+first+
            " polls="+ticks+" elapsed_ms="+(System.nanoTime()-start)/1_000_000);
        if(!advisor.status().startsWith(expected))throw new AssertionError(advisor.status());
        if(!expected.equals("accepted")&&!order.equals(observation.alternatives()))throw new AssertionError(order);
    }
}
