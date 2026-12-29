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
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import static wasthatyou.darkness.events.DreadRefinementRules.*;

/** A few real evidence anchors can influence later ordinary hints. Never schedules a second event. */
final class DreadContinuity extends SavedData {
    record Thread(BlockPos pos,Theme theme,long created,long last,int uses){}
    private final List<Thread> threads=new ArrayList<>();
    private static DreadContinuity get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new Factory<>(DreadContinuity::new,DreadContinuity::load,null),"wty_dread_continuity");
    }
    private static DreadContinuity load(CompoundTag tag,HolderLookup.Provider lookup){
        var d=new DreadContinuity();ListTag list=tag.getList("Threads",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(MAX_THREADS,list.size());i++){
            var t=list.getCompound(i);
            try{if(t.contains("Pos"))d.threads.add(new Thread(BlockPos.of(t.getLong("Pos")),Theme.valueOf(t.getString("Theme")),t.getLong("Created"),t.getLong("Last"),Math.max(0,Math.min(MAX_THREAD_USES,t.getInt("Uses")))));}catch(IllegalArgumentException ignored){}
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        ListTag list=new ListTag();
        for(Thread t:threads){
            var n=new CompoundTag();n.putLong("Pos",t.pos.asLong());n.putString("Theme",t.theme.name());n.putLong("Created",t.created);n.putLong("Last",t.last);n.putInt("Uses",t.uses);list.add(n);
        }
        tag.put("Threads",list);return tag;
    }
    static void evidence(ServerLevel l,BlockPos pos,Theme theme){
        var d=get(l);long now=l.getGameTime();
        d.threads.removeIf(t->now<t.created||now-t.created>THREAD_MAX);
        // A repeated nearby construction does not refresh a thread's age or guarantee another appearance.
        if(d.threads.stream().anyMatch(t->t.pos.distSqr(pos)<24*24)){d.setDirty();return;}
        if(d.threads.size()>=MAX_THREADS)d.threads.removeFirst();
        d.threads.add(new Thread(pos.immutable(),theme,now,now,0));d.setDirty();
    }
    static Thread candidate(ServerPlayer p){
        var l=p.serverLevel();long now=l.getGameTime();Thread best=null;double closest=48*48;
        for(Thread t:get(l).threads){
            if(!threadEligible(now,t.created,t.last,t.uses)||!AlmostHuman.continuityAllowed(l,t.pos))continue;
            double distance=p.distanceToSqr(Vec3.atCenterOf(t.pos));
            if(distance<6*6||distance>closest)continue;
            best=t;closest=distance;
        }
        // No deterministic chain: most qualifying opportunities stay unrelated.
        return best!=null&&l.random.nextInt(100)<32?best:null;
    }
    static void used(ServerLevel l,Thread t){
        if(t==null)return;
        var d=get(l);int index=d.threads.indexOf(t);
        if(index>=0){d.threads.set(index,new Thread(t.pos,t.theme,t.created,l.getGameTime(),t.uses+1));d.setDirty();}
    }
    static int size(ServerLevel l){return l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)?get(l).threads.size():0;}
}
