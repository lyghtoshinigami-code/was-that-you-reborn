package wasthatyou.darkness.events;

import java.util.ArrayDeque;
import java.util.List;
import java.util.LinkedHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import static wasthatyou.darkness.events.PresencePlayerBrain.Goal;
import static wasthatyou.darkness.events.PresenceStrategy.Objective;

/** Save-local training history. An interrupted intention is not a failed attempt.
 * No body, path, player identifier or model text is serialised. */
final class PresenceExperience {
    static final int LIMIT=48;
    enum Result { CONFIRMED, PARTIAL, BLOCKED, STALLED, EXPIRED, REJECTED }
    record Intent(String dimension, Objective objective, Goal goal, PresenceKnowledge step) {}
    record Episode(Intent plan, Result result, int delta, int ticks) {}
    private final ArrayDeque<Episode> entries=new ArrayDeque<>();
    private Intent pending;
    // Durable aggregate, independent of the rolling episode buffer.
    private static final int MEMORY_LIMIT=2048;
    private record Key(String dimension, PresenceKnowledge step) {}
    private record Learning(int attempts,int successes,int partials,int stalls) {}
    private final LinkedHashMap<Key,Learning> learned=new LinkedHashMap<>();
    private record ProjectKey(String dimension,PresenceAutonomy.Project project) {}
    private record ProjectProgress(long retryAt,int failures) {}
    private final LinkedHashMap<ProjectKey,ProjectProgress> projects=new LinkedHashMap<>();
    private static final int PROJECT_LIMIT=256;
    private static int inc(int n){return Math.min(1_000_000,n+1);}
    private static boolean validDimension(String dim){return dim.length()<=128&&dim.matches("[a-z0-9_.-]+:[a-z0-9/._-]+");}
    private static <K,V> void putBounded(LinkedHashMap<K,V> map,K key,V value,int limit){
        map.remove(key);map.put(key,value);
        while(map.size()>limit)map.remove(map.keySet().iterator().next());
    }
    int attempts(String dimension,PresenceKnowledge step){
        return learned.getOrDefault(new Key(dimension,step),new Learning(0,0,0,0)).attempts;
    }
    private void learn(Episode e){
        if(e.plan.step==PresenceKnowledge.OTHER)return;
        var key=new Key(e.plan.dimension,e.plan.step);
        var old=learned.getOrDefault(key,new Learning(0,0,0,0));
        putBounded(learned,key,new Learning(inc(old.attempts),e.result==Result.CONFIRMED?inc(old.successes):old.successes,
            e.result==Result.PARTIAL?inc(old.partials):old.partials,e.result==Result.STALLED?inc(old.stalls):old.stalls),MEMORY_LIMIT);
    }
    boolean projectReady(String dimension,PresenceAutonomy.Project project,long now){
        var value=projects.get(new ProjectKey(dimension,project));return value==null||now>=value.retryAt;
    }
    void projectFinished(String dimension,PresenceAutonomy.Project project,long now,boolean success){
        if(project==PresenceAutonomy.Project.EQUIPMENT)return;
        var key=new ProjectKey(dimension,project);
        var old=projects.getOrDefault(key,new ProjectProgress(0,0));
        int failures=success?0:Math.min(6,old.failures+1);
        int delay=switch(project){case SHELTER,FARM -> 300;case DIAMOND,FOOD -> 60;case SURVEY -> 600;default -> 0;};
        if(!success)delay=Math.min(2400,Math.max(200,delay)*(1<<failures));
        putBounded(projects,key,new ProjectProgress(now+delay,failures),PROJECT_LIMIT);
    }

    Intent pending(String dimension) {
        return pending!=null && pending.dimension().equals(dimension)?pending:null;
    }
    void intend(Intent intent) { pending=intent; }
    void clearIntent() { pending=null; }
    void finish(Result result, int delta, int duration) {
        if(pending==null) return;
        var episode=new Episode(pending,result,delta,Math.max(0,duration));
        remember(episode);learn(episode);
        pending=null;
    }
    private void remember(Episode e) {
        if(entries.size()==LIMIT) entries.removeFirst();
        entries.addLast(e);
    }
    List<Episode> recent(String dimension, int max) {
        return entries.reversed().stream().filter(e->e.plan.dimension.equals(dimension))
            .limit(Math.clamp(max,0,LIMIT)).toList();
    }
    int feedback(String dimension, PresenceKnowledge step) {
        if(step==PresenceKnowledge.OTHER) return 0;
        int samples=0, adjustment=0;
        for(var e:entries.reversed()) {
            if(!e.plan.dimension.equals(dimension)||e.plan.step!=step) continue;
            adjustment+=switch(e.result) {
                case CONFIRMED -> 2;
                case PARTIAL -> 0;
                case BLOCKED, EXPIRED, REJECTED -> -3;
                case STALLED -> -5;
            };
            if(++samples==4) break;
        }
        var longTerm=learned.get(new Key(dimension,step));
        int prior=0;
        if(longTerm!=null&&longTerm.attempts>=5){
            double rate=(longTerm.successes+0.5*longTerm.partials+2.0)/(longTerm.attempts+4.0);
            prior=(int)Math.round(8*(rate-.5));
        }
        return Math.clamp(adjustment+prior,-12,6);
    }
    private static CompoundTag write(Intent i) {
        var n=new CompoundTag();
        n.putString("dimension",i.dimension);n.putString("objective",i.objective.name());
        n.putString("goal",i.goal.name());n.putString("step",i.step.name());
        return n;
    }
    private static Intent read(CompoundTag n) {
        String dim=n.getString("dimension");
        if(dim.length()>128||!dim.matches("[a-z0-9_.-]+:[a-z0-9/._-]+")) throw new IllegalArgumentException();
        var plan=new Intent(dim,Objective.valueOf(n.getString("objective")),
            Goal.valueOf(n.getString("goal")),PresenceKnowledge.valueOf(n.getString("step")));
        if(plan.goal==Goal.NONE || plan.step!=PresenceKnowledge.OTHER&&plan.step.goal!=plan.goal)
            throw new IllegalArgumentException();
        return plan;
    }
    CompoundTag save() {
        var n=new CompoundTag(); n.putInt("schema",2);
        if(pending!=null) n.put("pending",write(pending));
        var list=new ListTag();
        for(var e:entries) {
            var t=write(e.plan);t.putString("result",e.result.name());
            t.putInt("delta",e.delta);t.putInt("ticks",e.ticks);list.add(t);
        }
        n.put("episodes",list);
        var facts=new ListTag();
        for(var entry:learned.entrySet()){
            var key=entry.getKey();var v=entry.getValue();var t=new CompoundTag();
            t.putString("dimension",key.dimension);t.putString("step",key.step.name());
            t.putInt("attempts",v.attempts);t.putInt("successes",v.successes);t.putInt("partials",v.partials);t.putInt("stalls",v.stalls);facts.add(t);
        }
        n.put("learning",facts);
        var tasks=new ListTag();
        for(var entry:projects.entrySet()){
            var key=entry.getKey();var v=entry.getValue();var t=new CompoundTag();
            t.putString("dimension",key.dimension);t.putString("project",key.project.name());t.putLong("retry",v.retryAt);t.putInt("failures",v.failures);tasks.add(t);
        }
        n.put("projects",tasks);return n;
    }
    void load(CompoundTag n) {
        entries.clear(); learned.clear();projects.clear();pending=null;
        int schema=n.getInt("schema");if(schema!=1&&schema!=2)return;
        if(n.contains("pending")) try { pending=read(n.getCompound("pending")); }
        catch(IllegalArgumentException ignored) { pending=null; }
        var list=n.getList("episodes",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-LIMIT);i<list.size();i++) {
            var t=list.getCompound(i);
            try {
                if(t.getInt("ticks")>=0){var ep=new Episode(read(t),Result.valueOf(t.getString("result")),
                    t.getInt("delta"),t.getInt("ticks"));remember(ep);if(schema==1)learn(ep);}
            } catch(IllegalArgumentException ignored) { /* Discard only the incompatible record. */ }
        }
        if(schema==2){
            var facts=n.getList("learning",Tag.TAG_COMPOUND);
            for(int i=Math.max(0,facts.size()-MEMORY_LIMIT);i<facts.size();i++)try{
                var t=facts.getCompound(i);String dim=t.getString("dimension");var step=PresenceKnowledge.valueOf(t.getString("step"));
                int a=t.getInt("attempts"),s=t.getInt("successes"),p=t.getInt("partials"),st=t.getInt("stalls");
                if(validDimension(dim)&&step!=PresenceKnowledge.OTHER&&a>0&&a<=1_000_000&&s>=0&&p>=0&&st>=0&&(long)s+p+st<=a)
                    putBounded(learned,new Key(dim,step),new Learning(a,s,p,st),MEMORY_LIMIT);
            }catch(IllegalArgumentException ignored){}
            var tasks=n.getList("projects",Tag.TAG_COMPOUND);
            for(int i=Math.max(0,tasks.size()-PROJECT_LIMIT);i<tasks.size();i++)try{
                var t=tasks.getCompound(i);String dim=t.getString("dimension");var project=PresenceAutonomy.Project.valueOf(t.getString("project"));
                if(validDimension(dim)&&project!=PresenceAutonomy.Project.EQUIPMENT&&t.getLong("retry")>=0)
                    putBounded(projects,new ProjectKey(dim,project),new ProjectProgress(t.getLong("retry"),Math.clamp(t.getInt("failures"),0,6)),PROJECT_LIMIT);
            }catch(IllegalArgumentException ignored){}
        }
    }
}
