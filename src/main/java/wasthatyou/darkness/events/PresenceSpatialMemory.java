package wasthatyou.darkness.events;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;

/** Bounded world observations. Saved sites are hypotheses, not guaranteed resources. */
final class PresenceSpatialMemory {
    record Site(String dimension,BlockPos entry,BlockPos end,String heading,int depth,List<BlockPos> trail,
                int stone,int iron,long seen,long retry,int failures,boolean cave){}
    private final LinkedHashMap<String,Site> sites=new LinkedHashMap<>();
    private record Region(String dim,BlockPos pos,long tick){}
    private final ArrayDeque<Region> explored=new ArrayDeque<>();
    void visit(ServerLevel l,BlockPos p){
        String dim=dimension(l);
        explored.removeIf(r->r.dim().equals(dim)&&r.pos().distSqr(p)<16);
        explored.addLast(new Region(dim,p.immutable(),l.getGameTime()));
        while(explored.size()>96)explored.removeFirst();
    }
    double noveltyPenalty(ServerLevel l,BlockPos p){
        double score=0;String dim=dimension(l);
        for(var r:explored)if(r.dim().equals(dim)&&l.getGameTime()-r.tick()<24000)
            score+=Math.max(0,144-p.distSqr(r.pos()))*.12;
        return Math.min(80,score);
    }
    private String objective="";
    private String subtask="";
    private int required,stock;
    private static String dimension(ServerLevel l){return l.dimension().location().toString();}
    private static String key(String dim,BlockPos p){return dim+":"+p.asLong();}
    // Trails overlap. Invalidate the small, per-dimension index only when geometry changes.
    private final Map<String,Set<BlockPos>> protectedFloors=new HashMap<>();
    private void put(Site s){
        String k=key(s.dimension(),s.entry());var old=sites.remove(k);sites.put(k,s);
        if(old==null||!old.trail().equals(s.trail()))protectedFloors.remove(s.dimension());
        if(sites.size()>64)protectedFloors.remove(sites.remove(sites.keySet().iterator().next()).dimension());
    }
    boolean plan(String o,String sub,int need,int have){
        if(o.equals(objective)&&sub.equals(subtask)&&need==required&&have==stock)return false;
        objective=o;subtask=sub;required=need;stock=have;return true;
    }
    String status(){return objective+"/"+subtask+" resources="+stock+"/"+required+" sites="+sites.size()+" regions="+explored.size();}
    void remember(ServerLevel l,BlockPos entry,BlockPos end,Direction heading,int depth,Collection<BlockPos> trail,boolean cave){
        var dim=dimension(l);var old=sites.get(key(dim,entry));
        var route=new ArrayList<BlockPos>();for(var p:trail){if(route.size()>=48)break;route.add(p.immutable());}
        if(route.isEmpty())route.add(entry.immutable());
        if(old!=null&&old.depth()>depth&&!cave)return;
        put(new Site(dim,entry.immutable(),end.immutable(),heading==null?"":heading.getName(),depth,List.copyOf(route),
            old==null?0:old.stone(),old==null?0:old.iron(),l.getGameTime(),old==null?0:old.retry(),old==null?0:old.failures(),cave));
    }
    void yield(ServerLevel l,BlockPos entry,boolean iron){
        if(entry==null)return;
        var old=sites.get(key(dimension(l),entry));if(old==null)return;
        put(new Site(old.dimension(),old.entry(),old.end(),old.heading(),old.depth(),old.trail(),Math.min(1000,old.stone()+(iron?0:1)),Math.min(1000,old.iron()+(iron?1:0)),l.getGameTime(),0,0,old.cave()));
    }
    void failed(ServerLevel l,BlockPos entry){
        if(entry==null)return;var old=sites.get(key(dimension(l),entry));if(old==null)return;
        int failures=Math.min(5,old.failures()+1);
        put(new Site(old.dimension(),old.entry(),old.end(),old.heading(),old.depth(),old.trail(),old.stone(),old.iron(),old.seen(),l.getGameTime()+PresenceMiningRecovery.retryTicks(failures,old.iron()),failures,old.cave()));
    }
    List<Site> candidates(ServerLevel l,BlockPos origin,boolean iron){
        var out=new ArrayList<Site>();
        for(var s:sites.values())if(s.dimension().equals(dimension(l))&&s.retry()<=l.getGameTime()&&origin.distSqr(s.entry())<=64*64&&l.hasChunkAt(s.entry())&&(!iron||PresenceMiningRecovery.reuse(s.iron(),s.failures(),s.cave(),s.depth())))out.add(s);
        out.sort(Comparator.comparingDouble(s->origin.distSqr(s.entry())*.08-s.depth()*2-(iron?s.iron()*6+PresenceStrategy.ironAltitudeScore(s.end().getY())+(s.cave()?30:0):s.stone()*2)- (s.cave()?4:0)+s.failures()*10));
        return out;
    }
    boolean nearKnown(ServerLevel l,BlockPos p){
        for(var s:sites.values())if(s.dimension().equals(dimension(l))&&s.retry()<=l.getGameTime()&&s.failures()==0&&s.iron()>0&&p.distSqr(s.entry())<64)return true;
        return false;
    }
    boolean protects(ServerLevel l,BlockPos p){
        return protectedFloors.computeIfAbsent(dimension(l),dim->{
            var floors=new HashSet<BlockPos>();
            for(var site:sites.values())if(site.dimension().equals(dim))
                for(var step:site.trail())floors.add(step.below());
            return floors;
        }).contains(p);
    }
    CompoundTag save(){
        var n=new CompoundTag();n.putString("objective",objective);n.putString("subtask",subtask);n.putInt("required",required);n.putInt("stock",stock);
        var list=new ListTag();for(var s:sites.values()){
            var t=new CompoundTag();t.putString("dim",s.dimension());t.putLong("entry",s.entry().asLong());t.putLong("end",s.end().asLong());t.putString("heading",s.heading());t.putInt("depth",s.depth());
            t.putLongArray("trail",s.trail().stream().mapToLong(BlockPos::asLong).toArray());t.putInt("stone",s.stone());t.putInt("iron",s.iron());t.putLong("seen",s.seen());t.putLong("retry",s.retry());t.putInt("failures",s.failures());t.putBoolean("cave",s.cave());list.add(t);
        }n.put("sites",list);
        var regions=new ListTag();for(var r:explored){var t=new CompoundTag();t.putString("dim",r.dim());t.putLong("pos",r.pos().asLong());t.putLong("tick",r.tick());regions.add(t);}
        n.put("regions",regions);return n;
    }
    void load(CompoundTag n){
        sites.clear();explored.clear();protectedFloors.clear();
        objective=n.getString("objective");subtask=n.getString("subtask");required=n.getInt("required");stock=n.getInt("stock");
        var regions=n.getList("regions",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,regions.size()-96);i<regions.size();i++){var t=regions.getCompound(i);explored.addLast(new Region(t.getString("dim"),BlockPos.of(t.getLong("pos")),t.getLong("tick")));}
        var list=n.getList("sites",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-64);i<list.size();i++){
            var t=list.getCompound(i);var trail=new ArrayList<BlockPos>();for(long p:t.getLongArray("trail")){if(trail.size()>=48)break;trail.add(BlockPos.of(p));}
            if(trail.isEmpty())continue;
            put(new Site(t.getString("dim"),BlockPos.of(t.getLong("entry")),BlockPos.of(t.getLong("end")),t.getString("heading"),Math.max(0,t.getInt("depth")),List.copyOf(trail),t.getInt("stone"),t.getInt("iron"),t.getLong("seen"),t.getLong("retry"),t.getInt("failures"),t.getBoolean("cave")));
        }
    }
}
