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
    public record Evidence(String key,String kind,String player,String dimension,long pos,int count,long first,long last){}
    private final LinkedHashMap<String,Evidence> evidence=new LinkedHashMap<>();
    private final LinkedHashMap<String,Integer> skills=new LinkedHashMap<>();
    private static final int SKILL_LIMIT=1024;
    private final net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> carried=net.minecraft.core.NonNullList.withSize(42,net.minecraft.world.item.ItemStack.EMPTY);
    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR={net.minecraft.world.entity.EquipmentSlot.FEET,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.HEAD};
    private final PresenceWoodOrigin woodOrigin=new PresenceWoodOrigin();
    /** What the Other has watched a player do (seen / tried / worked), per player. Persisted with the world. */
    private OtherHabitLedger habits=new OtherHabitLedger();
    /** Scene cooldowns and the one-time home-discovery award. Persisted with the world. */
    private OtherSceneDirector scenes=new OtherSceneDirector();
    private final java.util.Map<UUID,String> habitSignature=new java.util.HashMap<>();
    OtherHabitLedger habits(){return habits;}
    OtherSceneDirector scenes(){return scenes;}
    void habitsChanged(){setDirty();}
    PresenceWoodOrigin woodOrigin(){return woodOrigin;}
    public static void playerPlacedWood(ServerLevel l,BlockPos p){
        var memory=get(l);memory.invalidateStation(l,p);if(memory.woodOrigin.record(l,p,PresenceWoodOrigin.Origin.PLAYER))memory.setDirty();
    }
    void placedWood(ServerLevel l,BlockPos p,boolean house){
        if(woodOrigin.record(l,p,house?PresenceWoodOrigin.Origin.HOUSE:PresenceWoodOrigin.Origin.SELF))setDirty();
    }
    void removedWood(ServerLevel l,BlockPos p){if(woodOrigin.forget(l,p))setDirty();}
    void abandonHouse(ServerLevel l){
        if(houseSite(l)==null||houseComplete(l))return;
        houseSite=null;houseWood="";houseComplete=false;setDirty();
    }
    private final PresenceExperience experience=new PresenceExperience();
    PresenceExperience experience(){ return experience; }
    private final PresenceSpatialMemory spatial=new PresenceSpatialMemory();
    PresenceSpatialMemory spatial(){return spatial;}
    private BlockPos home,houseSite,storage,workFurnace,workTable;
    private String workFurnaceDimension="",workTableDimension="";
    private boolean placedFurnace,placedTable;
    BlockPos workFurnace(ServerLevel l){return workFurnaceDimension.equals(l.dimension().location().toString())?workFurnace:null;}
    BlockPos workTable(ServerLevel l){return workTableDimension.equals(l.dimension().location().toString())?workTable:null;}
    void rememberFurnace(ServerLevel l,BlockPos p){if(!java.util.Objects.equals(workFurnace(l),p)||p==null)placedFurnace=false;workFurnace=p==null?null:p.immutable();workFurnaceDimension=l.dimension().location().toString();setDirty();}
    void rememberWorkTable(ServerLevel l,BlockPos p){if(!java.util.Objects.equals(workTable(l),p)||p==null)placedTable=false;workTable=p==null?null:p.immutable();workTableDimension=l.dimension().location().toString();setDirty();}
    void placedWorkFurnace(ServerLevel l,BlockPos p){rememberFurnace(l,p);placedFurnace=true;setDirty();}
    void placedWorkTable(ServerLevel l,BlockPos p){rememberWorkTable(l,p);placedTable=true;setDirty();}
    boolean ownsFurnace(ServerLevel l,BlockPos p){return p!=null&&placedFurnace&&p.equals(workFurnace(l));}
    boolean ownsTable(ServerLevel l,BlockPos p){return p!=null&&placedTable&&p.equals(workTable(l));}
    void invalidateStation(ServerLevel l,BlockPos p){
        if(p.equals(workFurnace(l)))rememberFurnace(l,null);
        if(p.equals(workTable(l)))rememberWorkTable(l,null);
    }
    private String storageDimension="";
    BlockPos storage(ServerLevel level){return storageDimension.equals(level.dimension().location().toString())?storage:null;}
    void rememberStorage(ServerLevel level,BlockPos pos){storage=pos.immutable();storageDimension=level.dimension().location().toString();setDirty();}
    private UUID autoOwner;
    UUID autoOwner(){return autoOwner;}
    void setAutoOwner(UUID owner){if(!java.util.Objects.equals(autoOwner,owner)){autoOwner=owner;setDirty();}}
    private String houseDimension="",houseWood="";
    String houseWood(){return houseWood;}
    void houseWood(String wood){if(!houseWood.equals(wood)){houseWood=wood;setDirty();}}
    private boolean houseComplete;
    BlockPos houseSite(ServerLevel level){return houseDimension.equals(level.dimension().location().toString())?houseSite:null;}
    boolean houseComplete(ServerLevel level){return houseSite(level)!=null&&houseComplete;}
    void planHouse(ServerLevel level,BlockPos site){if(!site.equals(houseSite(level)))houseWood="";houseSite=site.immutable();houseDimension=level.dimension().location().toString();houseComplete=false;setDirty();}
    void finishHouse(ServerLevel level,BlockPos site){planHouse(level,site);houseComplete=true;rememberHome(level,site);setDirty();}
    private String homeDimension="";
    private long lastHomeNight=Long.MIN_VALUE;
    long lastHomeNight(){return lastHomeNight;}
    void recordHomeNight(long day){if(lastHomeNight!=day){lastHomeNight=day;setDirty();}}
    private PresenceMemory(){}
    BlockPos home(ServerLevel level){
        return home!=null&&homeDimension.equals(level.dimension().location().toString())?home:null;
    }
    void rememberHome(ServerLevel level,BlockPos pos){
        home=pos.immutable();homeDimension=level.dimension().location().toString();lastHomeNight=Math.floorDiv(level.getDayTime(),24000L);setDirty();
    }
    void restoreInventory(net.minecraft.world.SimpleContainer inventory,OtherPresenceEntity body){
        for(int i=0;i<36;i++)inventory.setItem(i,carried.get(i).copy());
        body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,carried.get(36).copy());
        body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,carried.get(37).copy());
        for(int i=0;i<4;i++)body.setItemSlot(ARMOR[i],carried.get(38+i).copy());
    }
    void storeInventory(net.minecraft.world.SimpleContainer inventory,OtherPresenceEntity body){
        boolean changed=false;
        for(int i=0;i<42;i++){
            var stack=i<36?inventory.getItem(i):i==36?body.getMainHandItem():i==37?body.getOffhandItem():body.getItemBySlot(ARMOR[i-38]);
            if(!net.minecraft.world.item.ItemStack.matches(carried.get(i),stack)){carried.set(i,stack.copy());changed=true;}
        }
        if(changed)setDirty();
    }
    void clearInventory(){
        experience.clearIntent();
        for(int i=0;i<carried.size();i++)carried.set(i,net.minecraft.world.item.ItemStack.EMPTY);
        setDirty();
    }
    private static String skillKey(net.minecraft.world.item.ItemStack stack,String action){
        return BuiltInRegistries.ITEM.getKey(stack.getItem())+"|"+action;
    }
    public int skill(net.minecraft.world.item.ItemStack stack,String action){
        return skills.getOrDefault(skillKey(stack,action),0);
    }
    public void learnSkill(net.minecraft.world.item.ItemStack stack,String action){
        if(stack.isEmpty())return;
        String key=skillKey(stack,action);
        int value=skills.getOrDefault(key,0);
        if(value>=100)return;
        skills.remove(key);skills.put(key,value+1);
        while(skills.size()>SKILL_LIMIT)skills.remove(skills.keySet().iterator().next());
        setDirty();
    }
    int tactic(String name){return skills.getOrDefault("tactic|"+name,0);}
    void learnTactic(String name){
        String key="tactic|"+name;int value=skills.getOrDefault(key,0);
        if(value>=100)return;
        skills.remove(key);skills.put(key,value+1);
        while(skills.size()>SKILL_LIMIT)skills.remove(skills.keySet().iterator().next());
        setDirty();
    }
    public int skillCount(){return skills.size();}
    public static String miningAction(net.minecraft.world.level.block.state.BlockState state){
        return state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)?"mine_axe":
            state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)?"mine_pickaxe":
            state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL)?"mine_shovel":
            state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_HOE)?"mine_hoe":
            "mine_"+BuiltInRegistries.BLOCK.getKey(state.getBlock());
    }
    public static PresenceMemory get(ServerLevel level){
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(PresenceMemory::new,PresenceMemory::load,null),"wty_shared_presence_memory");
    }
    private static PresenceMemory load(CompoundTag n,HolderLookup.Provider provider){
        var m=new PresenceMemory();if(n.hasUUID("auto_owner"))m.autoOwner=n.getUUID("auto_owner");var list=n.getList("observations",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,list.size()-LIMIT);i<list.size();i++){
            var t=list.getCompound(i);var e=new Evidence(t.getString("key"),t.getString("kind"),t.getString("player"),t.getString("dimension"),t.getLong("pos"),t.getInt("count"),t.getLong("first"),t.getLong("last"));
            m.evidence.put(e.key(),e);
        }
        var learned=n.getList("skills",Tag.TAG_COMPOUND);
        for(int i=Math.max(0,learned.size()-SKILL_LIMIT);i<learned.size();i++){
            var t=learned.getCompound(i);String key=t.getString("key");int count=t.getInt("count");
            if(!key.isBlank()&&count>0)m.skills.put(key,Math.min(100,count));
        }
        net.minecraft.world.ContainerHelper.loadAllItems(n.getCompound("carried"),m.carried,provider);
        if(n.contains("home",Tag.TAG_LONG)&&n.contains("home_dimension",Tag.TAG_STRING)){m.home=BlockPos.of(n.getLong("home"));m.homeDimension=n.getString("home_dimension");}
        if(n.contains("storage_pos",Tag.TAG_LONG)){m.storage=BlockPos.of(n.getLong("storage_pos"));m.storageDimension=n.getString("storage_dimension");}
        if(n.contains("work_furnace",Tag.TAG_LONG)){m.workFurnace=BlockPos.of(n.getLong("work_furnace"));m.workFurnaceDimension=n.getString("work_furnace_dim");}
        if(n.contains("work_table",Tag.TAG_LONG)){m.workTable=BlockPos.of(n.getLong("work_table"));m.workTableDimension=n.getString("work_table_dim");}
        m.placedFurnace=m.workFurnace!=null&&n.getBoolean("placed_work_furnace");
        m.placedTable=m.workTable!=null&&n.getBoolean("placed_work_table");
        m.experience.load(n.getCompound("solo_experience"));
        m.spatial.load(n.getCompound("strategic_memory"));
        m.woodOrigin.load(n.getCompound("wood_origin"));
        m.habits=OtherHabitLedger.decode(n.getString("other_habits"));
        m.scenes=OtherSceneDirector.decode(n.getString("other_scenes"));
        m.houseWood=n.getString("house_wood");
        if(n.contains("house_site",Tag.TAG_LONG)){m.houseSite=BlockPos.of(n.getLong("house_site"));m.houseDimension=n.getString("house_dimension");m.houseComplete=n.getBoolean("house_complete");}
        if(n.contains("last_home_night",Tag.TAG_LONG))m.lastHomeNight=n.getLong("last_home_night");
        return m;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider provider){
        n.put("solo_experience",experience.save());
        n.put("strategic_memory",spatial.save());
        n.put("wood_origin",woodOrigin.save());
        if(autoOwner!=null)n.putUUID("auto_owner",autoOwner);
        var list=new ListTag();
        for(var e:evidence.values()){
            var t=new CompoundTag();t.putString("key",e.key());t.putString("kind",e.kind());t.putString("player",e.player());t.putString("dimension",e.dimension());
            t.putLong("pos",e.pos());t.putInt("count",e.count());t.putLong("first",e.first());t.putLong("last",e.last());list.add(t);
        }n.put("observations",list);
        var learned=new ListTag();for(var e:skills.entrySet()){
            var t=new CompoundTag();t.putString("key",e.getKey());t.putInt("count",e.getValue());learned.add(t);
        }
        n.put("skills",learned);
        var items=new CompoundTag();net.minecraft.world.ContainerHelper.saveAllItems(items,carried,provider);n.put("carried",items);
        if(storage!=null){n.putLong("storage_pos",storage.asLong());n.putString("storage_dimension",storageDimension);}
        if(workFurnace!=null){n.putLong("work_furnace",workFurnace.asLong());n.putString("work_furnace_dim",workFurnaceDimension);}
        if(workTable!=null){n.putLong("work_table",workTable.asLong());n.putString("work_table_dim",workTableDimension);}
        n.putBoolean("placed_work_furnace",placedFurnace);n.putBoolean("placed_work_table",placedTable);
        n.putString("other_habits",habits.encode());
        n.putString("other_scenes",scenes.encode());
        if(!houseWood.isEmpty())n.putString("house_wood",houseWood);
        if(houseSite!=null){n.putLong("house_site",houseSite.asLong());n.putString("house_dimension",houseDimension);n.putBoolean("house_complete",houseComplete);}
        if(home!=null){n.putLong("home",home.asLong());n.putString("home_dimension",homeDimension);n.putLong("last_home_night",lastHomeNight);}
        return n;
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
    public void learnActivity(ServerLevel level,UUID player,BlockPos pos,String activity){
        record(level,activity,player,pos,"direct_experience",0);
    }
    public int activityKnowledge(UUID player,String activity){
        int total=0;
        for(var e:evidence.values())if(e.kind().equals(activity)&&e.player().equals(player.toString()))total+=Math.min(10,e.count());
        return Math.min(100,total);
    }
    public void observeLocomotion(ServerLevel level,UUID player,String context,String gait){
        // Compact aggregate, independent of position; preserve existing evidence budget.
        record(level,"locomotion_"+context+"_"+gait,player,BlockPos.ZERO,"observed_gait",10);
    }
    public int locomotionSamples(UUID player,String context,String gait){
        int count=0;
        String kind="locomotion_"+context+"_"+gait;
        for(var e:evidence.values())if(e.kind().equals(kind)&&e.player().equals(player.toString()))count+=e.count();
        return count;
    }
    public int size(){return evidence.size();}
    public java.util.List<Evidence> snapshot(){return java.util.List.copyOf(evidence.values());}
    /** Historical familiarity only; never supplies a current position or hidden route. */
    public int familiarity(ServerLevel level,UUID player,BlockPos near){
        int total=0;String dim=level.dimension().location().toString();
        for(var e:evidence.values()){
            if(!e.kind().equals("visited_site")||!e.player().equals(player.toString())||!e.dimension().equals(dim))continue;
            if(BlockPos.of(e.pos()).distManhattan(near)<=16)total+=Math.min(4,e.count());
        }
        return Math.min(12,total);
    }
    private static boolean isGlass(net.minecraft.world.level.block.Block block){
        var id=BuiltInRegistries.BLOCK.getKey(block);
        if(!id.getNamespace().equals("minecraft"))return false;
        String name=id.getPath();
        return name.equals("glass")||name.equals("tinted_glass")||name.equals("glass_pane")
            ||name.endsWith("_stained_glass")||name.endsWith("_stained_glass_pane");
    }
    /** Records what the player holds in the off hand, but only if the Other could really see it. */
    private void learnHandHabit(ServerLevel level,Mob observer,ServerPlayer p,BlockPos at){
        var id=p.getUUID();var offhand=p.getOffhandItem();
        if(offhand.isEmpty()){habitSignature.remove(id);return;}
        String hand=BuiltInRegistries.ITEM.getKey(offhand.getItem()).toString();
        boolean dark=level.getMaxLocalRawBrightness(at)<8;
        String context=dark?"dark":level.canSeeSky(at)?"open":"covered";
        String signature=hand+"|"+context;
        if(signature.equals(habitSignature.get(id)))return;
        // observe() already required line of sight; distance and light decide whether the item is recognisable.
        if(!OtherSenses.witness(OtherSenses.Action.HAND_ITEM,observer.distanceTo(p),true,dark,0).knowsItem())return;
        habitSignature.put(id,signature);
        habits.witness(id,"offhand:"+hand,context,PursuerAdaptation.day(level));
        setDirty();
        OtherPresenceConfig.log("HABIT witnessed offhand:"+hand+" context="+context+" player="+id);
    }
    public void observe(Mob observer,ServerPlayer p,boolean detailed){
        if(!(observer.level() instanceof ServerLevel level)||p.level()!=level||!observer.hasLineOfSight(p))return;
        BlockPos at=p.blockPosition();
        BlockPos site=new BlockPos(Math.floorDiv(at.getX(),8)*8,Math.floorDiv(at.getY(),4)*4,Math.floorDiv(at.getZ(),8)*8);
        record(level,"visited_site",p.getUUID(),site,"",1200);
        if(!detailed)return;
        String item=BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        record(level,p.isSleeping()?"resting":p.isUsingItem()?"using_item":p.isSprinting()?"running":"present",p.getUUID(),site,item,200);
        if(observer instanceof OtherPresenceEntity)learnHandHabit(level,observer,p,at);
        for(ServerPlayer other:level.players()){
            if(other!=p&&other.isAlive()&&!other.isSpectator()&&other.distanceToSqr(p)<=36&&observer.hasLineOfSight(other))
                record(level,"seen_together",p.getUUID(),site,other.getUUID().toString(),600);
        }
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)for(int y=-1;y<=2;y++){
            var q=at.offset(x,y,z);if(!level.hasChunkAt(q))continue;
            var block=level.getBlockState(q).getBlock();
            boolean bed=block instanceof BedBlock;
            boolean entry=block instanceof DoorBlock||block instanceof FenceGateBlock||block instanceof TrapDoorBlock;
            var state=level.getBlockState(q);
            boolean structure=state.is(net.minecraft.tags.BlockTags.PLANKS)||isGlass(block)||block instanceof net.minecraft.world.level.block.IronBarsBlock;
            if(!bed&&!entry&&!structure)continue;
            var hit=level.clip(new ClipContext(observer.getEyePosition(),Vec3.atCenterOf(q),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,observer));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(q))continue;
            record(level,bed?"bed_seen":entry?"entrance_seen":"construction_sample",p.getUUID(),structure&&!entry&&!bed?site:q,"",600);
            if(bed&&p.isSleeping()&&q.distManhattan(at)<=2)record(level,"possible_residence",p.getUUID(),site,"observed_rest",1200);
            if(entry&&q.distManhattan(at)<=2)record(level,"near_entrance",p.getUUID(),q,"",400);
        }
    }
    /** Consecutive visible samples spanning an open door plane are crossing evidence, not a claim of ownership. */
    public void observeTransition(Mob observer,ServerPlayer p,Vec3 previous){
        if(!(observer.level() instanceof ServerLevel level)||p.level()!=level||!observer.hasLineOfSight(p)||previous.distanceToSqr(p.position())>16)return;
        Vec3 current=p.position();BlockPos at=p.blockPosition();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            var q=at.offset(x,0,z);if(!level.hasChunkAt(q))continue;
            var state=level.getBlockState(q);if(!(state.getBlock() instanceof DoorBlock)||!state.getValue(DoorBlock.OPEN))continue;
            var hit=level.clip(new ClipContext(observer.getEyePosition(),Vec3.atCenterOf(q),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,observer));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(q))continue;
            var axis=state.getValue(DoorBlock.FACING).getAxis();
            double plane=axis==net.minecraft.core.Direction.Axis.X?q.getX()+0.5:q.getZ()+0.5;
            double before=axis==net.minecraft.core.Direction.Axis.X?previous.x:previous.z,after=axis==net.minecraft.core.Direction.Axis.X?current.x:current.z;
            if((before-plane)*(after-plane)>=0)continue;
            double t=(plane-before)/(after-before);
            double cross=axis==net.minecraft.core.Direction.Axis.X?previous.z+(current.z-previous.z)*t:previous.x+(current.x-previous.x)*t;
            double edge=axis==net.minecraft.core.Direction.Axis.X?q.getZ():q.getX();
            if(cross>=edge&&cross<=edge+1)record(level,"door_crossing_seen",p.getUUID(),q,after>before?"positive":"negative",100);
        }
    }
}
