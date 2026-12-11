package wasthatyou.darkness.events;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Bounded shared evidence; a sample does not assert ownership or a hidden activity. */
public final class PresenceMemory extends SavedData {
    private static final int LIMIT=512;
    private record Evidence(String key,String kind,String player,String dimension,long pos,int count,long first,long last){}
    private final LinkedHashMap<String,Evidence> evidence=new LinkedHashMap<>();
    private PresenceMemory(){}
    public static PresenceMemory get(ServerLevel level){
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(PresenceMemory::new,PresenceMemory::load,null),"wty_shared_presence_memory");
    }
    private static PresenceMemory load(CompoundTag n,HolderLookup.Provider provider){
        var m=new PresenceMemory();var list=n.getList("observations",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-LIMIT);i<list.size();i++){
            var t=list.getCompound(i);var e=new Evidence(t.getString("key"),t.getString("kind"),t.getString("player"),t.getString("dimension"),t.getLong("pos"),t.getInt("count"),t.getLong("first"),t.getLong("last"));
            m.evidence.put(e.key(),e);
        }return m;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider provider){
        var list=new ListTag();
        for(var e:evidence.values()){
            var t=new CompoundTag();t.putString("key",e.key());t.putString("kind",e.kind());t.putString("player",e.player());t.putString("dimension",e.dimension());
            t.putLong("pos",e.pos());t.putInt("count",e.count());t.putLong("first",e.first());t.putLong("last",e.last());list.add(t);
        }n.put("observations",list);return n;
    }
    private void record(ServerLevel level,String kind,UUID player,BlockPos pos,String detail,int interval){
        long now=level.getGameTime();String dim=level.dimension().location().toString();
        String key=kind+"|"+player+"|"+dim+"|"+pos.asLong()+"|"+detail;
        var old=evidence.get(key);
        if(old!=null&&now-old.last()<interval)return;
        evidence.remove(key);evidence.put(key,new Evidence(key,kind,player.toString(),dim,pos.asLong(),old==null?1:Math.min(100000,old.count()+1),old==null?now:old.first(),now));
        while(evidence.size()>LIMIT)evidence.remove(evidence.keySet().iterator().next());
        setDirty();OtherPresenceConfig.log("LEARN "+kind+" count="+evidence.get(key).count()+" position="+pos);
    }
    public int size(){return evidence.size();}
    public void observe(Mob observer,ServerPlayer p,boolean detailed){
        if(!(observer.level() instanceof ServerLevel level)||p.level()!=level||!observer.hasLineOfSight(p))return;
        BlockPos at=p.blockPosition();
        BlockPos site=new BlockPos(Math.floorDiv(at.getX(),8)*8,Math.floorDiv(at.getY(),4)*4,Math.floorDiv(at.getZ(),8)*8);
        record(level,"visited_site",p.getUUID(),site,"",1200);
        if(!detailed)return;
        String item=BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        record(level,p.isSleeping()?"resting":p.isUsingItem()?"using_item":p.isSprinting()?"running":"present",p.getUUID(),site,item,200);
        for(ServerPlayer other:level.players()){
            if(other!=p&&other.isAlive()&&!other.isSpectator()&&other.distanceToSqr(p)<=36&&observer.hasLineOfSight(other))
                record(level,"seen_together",p.getUUID(),site,other.getUUID().toString(),600);
        }
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)for(int y=-1;y<=2;y++){
            var q=at.offset(x,y,z);if(!level.hasChunkAt(q))continue;
            var block=level.getBlockState(q).getBlock();
            boolean bed=block instanceof BedBlock;
            boolean entry=block instanceof DoorBlock||block instanceof FenceGateBlock||block instanceof TrapDoorBlock;
            if(!bed&&!entry)continue;
            var hit=level.clip(new ClipContext(observer.getEyePosition(),Vec3.atCenterOf(q),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,observer));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(q))continue;
            record(level,bed?"bed_seen":"entrance_seen",p.getUUID(),q,"",600);
            if(bed&&p.isSleeping()&&q.distManhattan(at)<=2)record(level,"possible_residence",p.getUUID(),site,"observed_rest",1200);
            if(entry&&q.distManhattan(at)<=2)record(level,"near_entrance",p.getUUID(),q,"",400);
        }
    }
}
