package wasthatyou.darkness.events;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Observed placement provenance plus conservative tree recognition for older terrain. */
final class PresenceWoodOrigin {
    enum Origin { PLAYER, SELF, HOUSE }
    private static final int LIMIT=32768;
    private record Key(String dim,long pos){}
    private final LinkedHashMap<Key,Origin> blocks=new LinkedHashMap<>();
    private static Key key(ServerLevel l,BlockPos p){return new Key(l.dimension().location().toString(),p.asLong());}
    static boolean wood(BlockState s){return s.is(BlockTags.LOGS)||s.is(BlockTags.PLANKS)||s.is(BlockTags.LEAVES);}
    boolean record(ServerLevel l,BlockPos p,Origin origin){
        if(!wood(l.getBlockState(p)))return false;
        var k=key(l,p);var old=blocks.remove(k);blocks.put(k,origin);
        while(blocks.size()>LIMIT)blocks.remove(blocks.keySet().iterator().next());
        return old!=origin;
    }
    boolean forget(ServerLevel l,BlockPos p){return blocks.remove(key(l,p))!=null;}
    Origin origin(ServerLevel l,BlockPos p){return blocks.get(key(l,p));}
    boolean placed(ServerLevel l,BlockPos p){return wood(l.getBlockState(p))&&origin(l,p)!=null;}
    boolean house(ServerLevel l,BlockPos p){return wood(l.getBlockState(p))&&origin(l,p)==Origin.HOUSE;}
    boolean naturalLog(ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p)||!l.getBlockState(p).is(BlockTags.LOGS)||placed(l,p))return false;
        var family=PresenceBuildingPalette.family(l.getBlockState(p));
        // A placed log adjacent to leaves is not sufficient. Unknown logs must
        // belong to a vertical trunk with natural, non-persistent foliage.
        boolean vertical=false;
        for(int y:new int[]{-1,1}){
            var q=p.above(y);
            if(l.hasChunkAt(q)&&!placed(l,q)&&l.getBlockState(q).is(BlockTags.LOGS)&&family.equals(PresenceBuildingPalette.family(l.getBlockState(q))))vertical=true;
        }
        if(!vertical)return false;
        for(int y=0;y<=6;y++)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            var q=p.offset(x,y,z);
            if(!l.hasChunkAt(q)||placed(l,q))continue;
            var s=l.getBlockState(q);
            if(s.is(BlockTags.LEAVES)&&s.hasProperty(LeavesBlock.PERSISTENT)&&!s.getValue(LeavesBlock.PERSISTENT))return true;
        }
        return false;
    }
    CompoundTag save(){
        var n=new CompoundTag();var list=new ListTag();
        for(var entry:blocks.entrySet()){
            var t=new CompoundTag();t.putString("dim",entry.getKey().dim());t.putLong("pos",entry.getKey().pos());t.putString("origin",entry.getValue().name());list.add(t);
        }n.put("blocks",list);return n;
    }
    void load(CompoundTag n){
        var list=n.getList("blocks",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-LIMIT);i<list.size();i++){
            var t=list.getCompound(i);try{blocks.put(new Key(t.getString("dim"),t.getLong("pos")),Origin.valueOf(t.getString("origin")));}catch(IllegalArgumentException ignored){}
        }
    }
}
