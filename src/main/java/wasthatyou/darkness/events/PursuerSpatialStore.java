package wasthatyou.darkness.events;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import wasthatyou.darkness.events.PursuerExplorer.Cell;

/** Each dimension owns its own navigation history, shared by Pursuer manifestations. */
final class PursuerSpatialStore extends SavedData {
    final PursuerSpatialMemory memory=new PursuerSpatialMemory();
    static final String KEY="wty_pursuer_spatial";
    private static final Factory<PursuerSpatialStore> FACTORY=
            new Factory<>(PursuerSpatialStore::new,PursuerSpatialStore::load,null);
    static PursuerSpatialStore get(ServerLevel level){
        return get(level.getDataStorage());
    }
    static PursuerSpatialStore get(net.minecraft.world.level.storage.DimensionDataStorage data){
        return data.computeIfAbsent(FACTORY,KEY);
    }
    private static Cell cell(CompoundTag tag,String prefix){
        return new Cell(tag.getInt(prefix+"X"),tag.getInt(prefix+"Y"),tag.getInt(prefix+"Z"));
    }
    private static void put(CompoundTag tag,String prefix,Cell cell){
        tag.putInt(prefix+"X",cell.x());tag.putInt(prefix+"Y",cell.y());tag.putInt(prefix+"Z",cell.z());
    }
    private static PursuerSpatialStore load(CompoundTag tag,HolderLookup.Provider provider){
        var store=new PursuerSpatialStore();
        var visits=tag.getList("visits",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,visits.size()-PursuerSpatialMemory.VISIT_LIMIT);i<visits.size();i++){
            var v=visits.getCompound(i);
            store.memory.restore(new PursuerSpatialMemory.Visit(cell(v,"p"),Math.max(0,Math.min(12,v.getInt("count"))),v.getLong("last")));
        }
        var edges=tag.getList("edges",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,edges.size()-PursuerSpatialMemory.EDGE_LIMIT);i<edges.size();i++){
            var e=edges.getCompound(i);
            store.memory.restore(new PursuerSpatialMemory.Transition(new PursuerSpatialMemory.Edge(cell(e,"a"),cell(e,"b")),
                    Math.max(0,Math.min(12,e.getInt("successes"))),Math.max(0,Math.min(8,e.getInt("failures"))),
                    e.getLong("last"),e.getLong("blockedUntil")));
        }
        return store;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        var visits=new ListTag();
        for(var visit:memory.visits()){
            var v=new CompoundTag();put(v,"p",visit.cell());v.putInt("count",visit.count());v.putLong("last",visit.last());visits.add(v);
        }
        var edges=new ListTag();
        for(var transition:memory.transitions()){
            var e=new CompoundTag();put(e,"a",transition.edge().from());put(e,"b",transition.edge().to());
            e.putInt("successes",transition.successes());e.putInt("failures",transition.failures());
            e.putLong("last",transition.last());e.putLong("blockedUntil",transition.blockedUntil());edges.add(e);
        }
        tag.put("visits",visits);tag.put("edges",edges);return tag;
    }
}
