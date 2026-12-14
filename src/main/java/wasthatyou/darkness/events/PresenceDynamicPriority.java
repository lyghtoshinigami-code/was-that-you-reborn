package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Comparator;
import java.util.function.ToDoubleFunction;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;

/** Recomputed evidence, bounded urgency, outcome feedback and commitment.
 * An absent candidate is not executable; a high score never makes it feasible. */
final class PresenceDynamicPriority {
    enum Trigger { ORE, CAVE, SHORTAGE, THREAT, STALL, HARVEST }
    private record Pulse(Goal goal,double strength,int start,int duration) {
        double value(int now) {
            long elapsed=(long)now-start;
            return elapsed<0||elapsed>=duration?0:strength*(duration-elapsed)/duration;
        }
    }
    private final EnumMap<Trigger,Pulse> pulses=new EnumMap<>(Trigger.class);
    void stimulate(Trigger trigger,Goal goal,double intensity,int duration) {
        if(goal!=Goal.NONE&&Double.isFinite(intensity)&&duration>0)
            pulses.put(trigger,new Pulse(goal,Math.clamp(intensity,-40,40),tick,Math.min(600,duration)));
    }
    void clear(Trigger reason){pulses.remove(reason);}
    void veto(Goal g){candidates.remove(g);}
    void assess(Goal g,boolean possible,int cost,int risk,int feedback,boolean continuing){
        if(!possible){ veto(g);return; }
        add(g,-Math.clamp(cost,0,480)/40.0,"time");
        add(g,-Math.clamp(risk,0,24),"risk");
        add(g,Math.clamp(feedback,-12,6),"experience");
        if(continuing)add(g,9,"continuity");
    }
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
        if(goal==Goal.NONE||!Double.isFinite(base))return;
        var old=candidates.get(goal);
        if(old==null||base>old.score())candidates.put(goal,new Signal(base,reason));
    }
    void add(Goal goal,double amount,String reason){
        var old=candidates.get(goal);
        if(old!=null&&amount!=0&&Double.isFinite(amount))candidates.put(goal,new Signal(old.score()+amount,old.reason()+";"+reason));
    }
    Goal rank(Goal running,ToDoubleFunction<Goal> temperament){
        waiting.keySet().removeIf(g->!candidates.containsKey(g)||g==running);
        pulses.values().removeIf(p->p.value(tick)==0);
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
            double drive=0;
            for(var pulse:pulses.values())if(pulse.goal()==g)drive+=pulse.value(tick);
            double net=entry.getValue().score()+Math.clamp(drive,-45,45)+urgency+mood-recovery-penalty;
            scores.put(g,Math.clamp(net,-200,200));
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
        tick=age;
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
        return out.append("] triggers=").append(pulses.keySet()).append(" switch=").append(lastSwitchReason).toString();
    }
}
