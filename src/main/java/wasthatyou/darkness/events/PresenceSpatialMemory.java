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
    private String objective="";
    private String subtask="";
    private int required,stock;
    private static String dimension(ServerLevel l){return l.dimension().location().toString();}
    private static String key(String dim,BlockPos p){return dim+":"+p.asLong();}
    private void put(Site s){
        String k=key(s.dimension(),s.entry());sites.remove(k);sites.put(k,s);
        while(sites.size()>64)sites.remove(sites.keySet().iterator().next());
    }
    boolean plan(String o,String sub,int need,int have){
        if(o.equals(objective)&&sub.equals(subtask)&&need==required&&have==stock)return false;
        objective=o;subtask=sub;required=need;stock=have;return true;
    }
    String status(){return objective+"/"+subtask+" resources="+stock+"/"+required+" sites="+sites.size();}
    void remember(ServerLevel l,BlockPos entry,BlockPos end,Direction heading,int depth,Collection<BlockPos> trail,boolean cave){
        var dim=dimension(l);var old=sites.get(key(dim,entry));
        var route=new ArrayList<BlockPos>();for(var p:trail){if(route.size()>=48)break;route.add(p.immutable());}
        if(route.isEmpty())route.add(entry.immutable());
        if(old!=null&&old.depth()>depth&&!cave)return;
        put(new Site(dim,entry.immutable(),end.immutable(),heading==null?"":heading.getName(),depth,List.copyOf(route),
            old==null?0:old.stone(),old==null?0:old.iron(),l.getGameTime(),0,0,cave));
    }
    void yield(ServerLevel l,BlockPos entry,boolean iron){
        if(entry==null)return;
        var old=sites.get(key(dimension(l),entry));if(old==null)return;
        put(new Site(old.dimension(),old.entry(),old.end(),old.heading(),old.depth(),old.trail(),Math.min(1000,old.stone()+(iron?0:1)),Math.min(1000,old.iron()+(iron?1:0)),l.getGameTime(),0,0,old.cave()));
    }
    void failed(ServerLevel l,BlockPos entry){
        if(entry==null)return;var old=sites.get(key(dimension(l),entry));if(old==null)return;
        int failures=Math.min(5,old.failures()+1);
        put(new Site(old.dimension(),old.entry(),old.end(),old.heading(),old.depth(),old.trail(),old.stone(),old.iron(),old.seen(),l.getGameTime()+1200L*failures,failures,old.cave()));
    }
    List<Site> candidates(ServerLevel l,BlockPos origin,boolean iron){
        var out=new ArrayList<Site>();
        for(var s:sites.values())if(s.dimension().equals(dimension(l))&&s.retry()<=l.getGameTime()&&origin.distSqr(s.entry())<=64*64&&l.hasChunkAt(s.entry()))out.add(s);
        out.sort(Comparator.comparingDouble(s->origin.distSqr(s.entry())*.08-s.depth()*2-(iron?s.iron()*4+PresenceStrategy.ironAltitudeScore(s.end().getY()):s.stone()*2)- (s.cave()?4:0)+s.failures()*10));
        return out;
    }
    boolean nearKnown(ServerLevel l,BlockPos p){
        for(var s:sites.values())if(s.dimension().equals(dimension(l))&&p.distSqr(s.entry())<64)return true;
        return false;
    }
    boolean protects(ServerLevel l,BlockPos p){
        for(var s:sites.values())if(s.dimension().equals(dimension(l)))for(var step:s.trail())if(step.below().equals(p))return true;
        return false;
    }
    CompoundTag save(){
        var n=new CompoundTag();n.putString("objective",objective);n.putString("subtask",subtask);n.putInt("required",required);n.putInt("stock",stock);
        var list=new ListTag();for(var s:sites.values()){
            var t=new CompoundTag();t.putString("dim",s.dimension());t.putLong("entry",s.entry().asLong());t.putLong("end",s.end().asLong());t.putString("heading",s.heading());t.putInt("depth",s.depth());
            t.putLongArray("trail",s.trail().stream().mapToLong(BlockPos::asLong).toArray());t.putInt("stone",s.stone());t.putInt("iron",s.iron());t.putLong("seen",s.seen());t.putLong("retry",s.retry());t.putInt("failures",s.failures());t.putBoolean("cave",s.cave());list.add(t);
        }n.put("sites",list);return n;
    }
    void load(CompoundTag n){
        objective=n.getString("objective");subtask=n.getString("subtask");required=n.getInt("required");stock=n.getInt("stock");
        var list=n.getList("sites",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-64);i<list.size();i++){
            var t=list.getCompound(i);var trail=new ArrayList<BlockPos>();for(long p:t.getLongArray("trail")){if(trail.size()>=48)break;trail.add(BlockPos.of(p));}
            if(trail.isEmpty())continue;
            put(new Site(t.getString("dim"),BlockPos.of(t.getLong("entry")),BlockPos.of(t.getLong("end")),t.getString("heading"),Math.max(0,t.getInt("depth")),List.copyOf(trail),t.getInt("stone"),t.getInt("iron"),t.getLong("seen"),t.getLong("retry"),t.getInt("failures"),t.getBoolean("cave")));
        }
    }
}
