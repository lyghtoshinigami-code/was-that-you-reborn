package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Comparator;
import java.util.function.ToDoubleFunction;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;

/** Recomputed evidence, bounded urgency, outcome feedback and commitment.
 * An absent candidate is not executable; a high score never makes it feasible. */
final class PresenceDynamicPriority {
    private record Signal(double score,String reason){}
    private final EnumMap<Goal,Signal> candidates=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Double> scores=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> waiting=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> successAt=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> failureAt=new EnumMap<>(Goal.class);
    private final EnumMap<Goal,Integer> failures=new EnumMap<>(Goal.class);
    private int tick,startedAt=-1000,lastSwitch=-1000;
    private Goal winner=Goal.NONE;
    private String lastSwitchReason="none";
    void begin(int age){tick=age;candidates.clear();scores.clear();}
    void offer(Goal goal,double base,String reason){
        if(goal==Goal.NONE)return;
        var old=candidates.get(goal);
        if(old==null||base>old.score())candidates.put(goal,new Signal(base,reason));
    }
    void add(Goal goal,double amount,String reason){
        var old=candidates.get(goal);
        if(old!=null&&amount!=0)candidates.put(goal,new Signal(old.score()+amount,old.reason()+";"+reason));
    }
    Goal rank(Goal running,ToDoubleFunction<Goal> temperament){
        waiting.keySet().removeIf(g->!candidates.containsKey(g)||g==running);
        winner=Goal.NONE;
        for(var entry:candidates.entrySet()){
            var g=entry.getKey();
            int since=waiting.computeIfAbsent(g,k->tick);
            double urgency=g==running?0:Math.min(18,Math.max(0,tick-since)/100.0);
            int successAge=tick-successAt.getOrDefault(g,-100000);
            int failureAge=tick-failureAt.getOrDefault(g,-100000);
            double recovery=successAge<160?10*(1-successAge/160.0):0;
            double penalty=failureAge<400?Math.min(24,6*failures.getOrDefault(g,0))*(1-failureAge/400.0):0;
            double mood=Math.max(-8,Math.min(8,(temperament.applyAsDouble(g)-1)*8));
            scores.put(g,entry.getValue().score()+urgency+mood-recovery-penalty);
            if(winner==Goal.NONE||score(g)>score(winner))winner=g;
        }
        return winner;
    }
    double score(Goal g){return scores.getOrDefault(g,-1000.0);}
    void started(Goal goal,int age){startedAt=age;waiting.remove(goal);}
    boolean shouldSwitch(Goal current,Goal next,int age,boolean interruptible){
        if(!interruptible||next==Goal.NONE||current==next||age-startedAt<50||age-lastSwitch<80)return false;
        return score(next)>=score(current)+25;
    }
    void switched(Goal from,Goal to,int age){
        lastSwitch=age;lastSwitchReason=from+"->"+to;
    }
    void finished(Goal goal,int age,boolean success){
        if(goal==Goal.NONE)return;
        waiting.remove(goal);
        if(success){successAt.put(goal,age);failures.remove(goal);failureAt.remove(goal);}
        else{failureAt.put(goal,age);failures.merge(goal,1,(a,b)->Math.min(4,a+b));}
    }
    String status(){
        var ordered=new ArrayList<>(scores.keySet());
        ordered.sort(Comparator.comparingDouble(this::score).reversed());
        var out=new StringBuilder("winner=").append(winner).append(" [");
        for(int i=0;i<Math.min(4,ordered.size());i++){
            var g=ordered.get(i);if(i>0)out.append(", ");
            out.append(g).append("=").append(Math.round(score(g))).append("(").append(candidates.get(g).reason()).append(")");
        }
        return out.append("] switch=").append(lastSwitchReason).toString();
    }
}
