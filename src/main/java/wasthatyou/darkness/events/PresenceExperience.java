package wasthatyou.darkness.events;

import java.util.ArrayDeque;
import java.util.List;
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

    Intent pending(String dimension) {
        return pending!=null && pending.dimension().equals(dimension)?pending:null;
    }
    void intend(Intent intent) { pending=intent; }
    void clearIntent() { pending=null; }
    void finish(Result result, int delta, int duration) {
        if(pending==null) return;
        remember(new Episode(pending,result,delta,Math.max(0,duration)));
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
        return Math.clamp(adjustment,-12,6);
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
        var n=new CompoundTag(); n.putInt("schema",1);
        if(pending!=null) n.put("pending",write(pending));
        var list=new ListTag();
        for(var e:entries) {
            var t=write(e.plan);t.putString("result",e.result.name());
            t.putInt("delta",e.delta);t.putInt("ticks",e.ticks);list.add(t);
        }
        n.put("episodes",list); return n;
    }
    void load(CompoundTag n) {
        entries.clear(); pending=null;
        if(n.getInt("schema")!=1) return;
        if(n.contains("pending")) try { pending=read(n.getCompound("pending")); }
        catch(IllegalArgumentException ignored) { pending=null; }
        var list=n.getList("episodes",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-LIMIT);i<list.size();i++) {
            var t=list.getCompound(i);
            try {
                if(t.getInt("ticks")>=0) remember(new Episode(read(t),Result.valueOf(t.getString("result")),
                    t.getInt("delta"),t.getInt("ticks")));
            } catch(IllegalArgumentException ignored) { /* Discard only the incompatible record. */ }
        }
    }
}
