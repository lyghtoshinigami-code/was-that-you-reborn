package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import static wasthatyou.darkness.events.NearMissRules.*;

/** World-local, bounded history of the mod's own camps, not a persistent actor. */
final class NearMissSites extends SavedData {
    private record Camp(BlockPos bench,BlockPos furnace,List<BlockPos> additions,long lastVisit,long changed,int stage){}
    private final List<Camp> camps=new ArrayList<>();
    private static NearMissSites get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new Factory<>(NearMissSites::new,NearMissSites::load,null),"wty_near_miss_sites");
    }
    private static NearMissSites load(CompoundTag t,HolderLookup.Provider lookup){
        NearMissSites d=new NearMissSites();ListTag rows=t.getList("Camps",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(MAX_CAMPS,rows.size());i++){
            CompoundTag row=rows.getCompound(i);
            if(!row.contains("Bench")||!row.contains("Furnace"))continue;
            var additions=new ArrayList<BlockPos>();long[] cells=row.getLongArray("Additions");
            for(int j=0;j<Math.min(4,cells.length);j++)additions.add(BlockPos.of(cells[j]));
            d.camps.add(new Camp(BlockPos.of(row.getLong("Bench")),BlockPos.of(row.getLong("Furnace")),List.copyOf(additions),
                row.contains("Visit")?row.getLong("Visit"):-1,Math.max(0,row.getLong("Changed")),Math.max(0,Math.min(2,row.getInt("Stage")))));
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
        ListTag rows=new ListTag();
        for(Camp camp:camps){
            CompoundTag row=new CompoundTag();row.putLong("Bench",camp.bench.asLong());row.putLong("Furnace",camp.furnace.asLong());
            row.putLongArray("Additions",camp.additions.stream().mapToLong(BlockPos::asLong).toArray());
            row.putLong("Visit",camp.lastVisit);row.putLong("Changed",camp.changed);row.putInt("Stage",camp.stage);rows.add(row);
        }
        t.put("Camps",rows);return t;
    }
    static void sample(ServerPlayer p){
        ServerLevel l=p.serverLevel();long now=l.getGameTime();
        if(now%200!=0||!p.isAlive()||p.isSpectator()||p.isCreative()||p.isSleeping()||!l.dimension().equals(Level.OVERWORLD))return;
        NearMissSites d=get(l);
        for(int i=0;i<d.camps.size();i++){
            Camp c=d.camps.get(i);
            if(c.stage>=2||!l.hasChunkAt(c.bench)||p.distanceToSqr(Vec3.atCenterOf(c.bench))>12*12)continue;
            d.camps.set(i,new Camp(c.bench,c.furnace,c.additions,now,c.changed,c.stage));d.setDirty();
        }
    }
    static BlockPos encounter(ServerPlayer p){
        ServerLevel l=p.serverLevel();long now=l.getGameTime();NearMissSites d=get(l);
        // Revisit a previously discovered camp only after the player has left it for an active game day.
        for(int i=0;i<d.camps.size();i++){
            Camp c=d.camps.get(i);double delta=p.distanceToSqr(Vec3.atCenterOf(c.bench));
            if(c.lastVisit<=c.changed||!campReady(now,c.lastVisit,c.stage)||delta<16*16||delta>48*48)continue;
            var added=AlmostHuman.extendNearCamp(p,c.bench,c.furnace,c.additions);
            if(added.isEmpty())continue;
            var all=new ArrayList<>(c.additions);all.addAll(added);
            d.camps.set(i,new Camp(c.bench,c.furnace,List.copyOf(all),-1,now,c.stage+1));d.setDirty();
            return c.bench;
        }
        if(d.camps.size()>=MAX_CAMPS)return null;
        var site=AlmostHuman.tryNearPlace(p,AlmostHumanRules.Kind.WARM_FURNACE);
        if(site==null||site.furnace()==null)return null;
        d.camps.add(new Camp(site.anchor(),site.furnace(),List.of(),-1,now,0));d.setDirty();
        return site.anchor();
    }
    static int count(ServerLevel l){return l.dimension().equals(Level.OVERWORLD)?get(l).camps.size():0;}
}
