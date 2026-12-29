package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import static wasthatyou.darkness.events.FalseComfortRules.*;

/** Bounded world-local memory of in-game locations, not an entity or a player activity log. */
final class SafeHaven extends SavedData {
    private final Map<UUID,List<Site>> players=new HashMap<>();
    private static SafeHaven get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new Factory<>(SafeHaven::new,SafeHaven::load,null),"wty_safe_haven");
    }
    private static SafeHaven load(CompoundTag t,HolderLookup.Provider lookup){
        SafeHaven d=new SafeHaven();ListTag entries=t.getList("Players",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(entries.size(),MAX_PLAYERS);i++){
            CompoundTag row=entries.getCompound(i);if(!row.hasUUID("Owner"))continue;
            ListTag data=row.getList("Sites",Tag.TAG_COMPOUND);var sites=new ArrayList<Site>();
            for(int j=0;j<Math.min(data.size(),MAX_SITES);j++){
                CompoundTag s=data.getCompound(j);
                int count=Math.max(1,Math.min(MAX_SAMPLES,s.getInt("Samples")));
                sites.add(new Site(s.getInt("X"),s.getInt("Y"),s.getInt("Z"),count,Math.max(0,s.getLong("Seen"))));
            }
            d.players.put(row.getUUID("Owner"),List.copyOf(sites));
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
        ListTag entries=new ListTag();
        for(var entry:players.entrySet()){
            CompoundTag row=new CompoundTag();row.putUUID("Owner",entry.getKey());ListTag sites=new ListTag();
            for(Site s:entry.getValue()){
                CompoundTag data=new CompoundTag();data.putInt("X",s.x());data.putInt("Y",s.y());data.putInt("Z",s.z());
                data.putInt("Samples",s.samples());data.putLong("Seen",s.lastSeen());sites.add(data);
            }
            row.put("Sites",sites);entries.add(row);
        }
        t.put("Players",entries);return t;
    }
    static void sample(ServerPlayer p,int light,int exposure){
        ServerLevel l=p.serverLevel();long now=l.getGameTime();
        if(now%SAMPLE_TICKS!=0||light<8||exposure>0||!l.dimension().equals(Level.OVERWORLD)
                ||!p.isAlive()||p.isCreative()||p.isSpectator()||p.isSleeping())return;
        SafeHaven d=get(l);UUID id=p.getUUID();
        if(!d.players.containsKey(id)&&d.players.size()>=MAX_PLAYERS)return;
        var at=p.blockPosition();var old=d.players.getOrDefault(id,List.of());
        var next=observe(old,at.getX(),at.getY(),at.getZ(),now);
        if(!next.equals(old)){d.players.put(id,next);d.setDirty();}
    }
    static boolean near(ServerPlayer p){
        if(!p.serverLevel().dimension().equals(Level.OVERWORLD))return false;
        var pos=p.blockPosition();
        return familiar(get(p.serverLevel()).players.getOrDefault(p.getUUID(),List.of()),pos.getX(),pos.getY(),pos.getZ());
    }
    static int count(ServerPlayer p){
        if(!p.serverLevel().dimension().equals(Level.OVERWORLD))return 0;
        return (int)get(p.serverLevel()).players.getOrDefault(p.getUUID(),List.of()).stream().filter(Site::familiar).count();
    }
    static void forget(ServerPlayer p){
        SafeHaven d=get(p.serverLevel());if(d.players.remove(p.getUUID())!=null)d.setDirty();
    }
}
