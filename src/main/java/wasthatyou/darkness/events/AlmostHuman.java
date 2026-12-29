package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static wasthatyou.darkness.events.AlmostHumanRules.*;

/** Stateless terrain planner plus a small saved protection/history ledger. No actor or chunk tickets. */
public final class AlmostHuman {
    private AlmostHuman(){}
    static final class Ledger extends SavedData {
        final Set<Long> touched=new HashSet<>();
        final List<BlockPos> recent=new ArrayList<>();
        boolean saturated;
        long traces;
        static Ledger load(CompoundTag t,HolderLookup.Provider lookup){
            Ledger d=new Ledger();
            long[] chunks=t.getLongArray("Touched");
            for(int i=0;i<Math.min(chunks.length,MAX_TOUCHED_CHUNKS);i++)d.touched.add(chunks[i]);
            long[] sites=t.getLongArray("Sites");
            for(int i=Math.max(0,sites.length-MAX_RECENT_SITES);i<sites.length;i++)d.recent.add(BlockPos.of(sites[i]));
            d.saturated=t.getBoolean("Saturated")||chunks.length>=MAX_TOUCHED_CHUNKS;
            d.traces=t.getLong("Traces");return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
            t.putLongArray("Touched",touched.stream().mapToLong(Long::longValue).toArray());
            t.putLongArray("Sites",recent.stream().mapToLong(BlockPos::asLong).toArray());
            t.putBoolean("Saturated",saturated);t.putLong("Traces",traces);return t;
        }
        boolean nearSite(BlockPos q){
            for(BlockPos site:recent)if(site.distSqr(q)<SITE_SPACING*SITE_SPACING)return true;
            return false;
        }
        boolean protectedAt(BlockPos q){
            if(saturated)return true;
            // Include a buffer across chunk borders; a small build may cross more than one chunk.
            for(int dx:new int[]{-4,0,4})for(int dz:new int[]{-4,0,4})
                if(touched.contains(chunkKey(q.getX()+dx,q.getZ()+dz)))return true;
            return false;
        }
        void recordSite(BlockPos q){
            recent.add(q.immutable());if(recent.size()>MAX_RECENT_SITES)recent.removeFirst();
            traces++;setDirty();
        }
    }
    private static Ledger ledger(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ledger::new,Ledger::load,null),"wty_almost_human");
    }
    /** Called only for actual successful player block edits. Store coarse chunks, not player identities. */
    public static void recordPlayerEdit(ServerLevel l,BlockPos pos){
        if(!l.dimension().equals(Level.OVERWORLD))return;
        Ledger d=ledger(l);
        if(d.saturated)return;
        if(d.touched.add(chunkKey(pos.getX(),pos.getZ()))){
            if(d.touched.size()>=MAX_TOUCHED_CHUNKS)d.saturated=true;
            d.setDirty();
        }
    }
    static boolean continuityAllowed(ServerLevel l,BlockPos q){return loaded(l,q)&&!ledger(l).protectedAt(q);}
    static String status(ServerLevel l){
        Ledger d=ledger(l);
        return "Almost Human | traces="+d.traces+" | protected chunks="+d.touched.size()+(d.saturated?" (world edits suspended)":"");
    }
    static boolean underground(ServerLevel l,BlockPos pos){
        if(!l.hasChunkAt(pos))return false;
        int surface=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ());
        return pos.getY()<surface-3&&!l.canSeeSky(pos);
    }
    private record Edit(BlockPos pos,BlockState before,BlockState after){}
    private static final class Plan {
        final BlockPos anchor;
        final LinkedHashMap<BlockPos,Edit> edits=new LinkedHashMap<>();
        BlockPos furnace;
        boolean warm;
        ItemStack drop=ItemStack.EMPTY;
        Plan(BlockPos anchor){this.anchor=anchor.immutable();}
        boolean change(ServerLevel l,BlockPos pos,BlockState state){
            if(!loaded(l,pos)||edits.size()>=MAX_EDITS||edits.containsKey(pos))return false;
            BlockState old=l.getBlockState(pos);
            if(old==state)return false;
            edits.put(pos.immutable(),new Edit(pos.immutable(),old,state));return true;
        }
        boolean place(ServerLevel l,BlockPos pos,BlockState state){
            return loaded(l,pos)&&l.getBlockState(pos).isAir()&&change(l,pos,state);
        }
    }
    private static boolean loaded(ServerLevel l,BlockPos q){
        return q.getY()>=l.getMinBuildHeight()&&q.getY()<l.getMaxBuildHeight()
            &&l.hasChunkAt(q)&&l.getWorldBorder().isWithinBounds(q);
    }
    private static boolean air(ServerLevel l,BlockPos q){
        return loaded(l,q)&&l.getBlockState(q).isAir()&&l.getFluidState(q).isEmpty();
    }
    private static boolean natural(BlockState s){
        return rock(s)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)
            ||s.is(Blocks.PODZOL)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.MOSS_BLOCK)
            ||s.is(Blocks.MYCELIUM)||s.is(Blocks.SAND)||s.is(Blocks.GRAVEL);
    }
    private static boolean soil(BlockState s){return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT);}
    private static boolean rock(BlockState s){
        return s.is(Blocks.STONE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.GRANITE)||s.is(Blocks.DIORITE)||s.is(Blocks.ANDESITE)
            ||s.is(Blocks.TUFF)||s.is(Blocks.CALCITE);
    }
    private static boolean commonOre(BlockState s){
        return s.is(Blocks.COAL_ORE)||s.is(Blocks.DEEPSLATE_COAL_ORE)||s.is(Blocks.COPPER_ORE)||s.is(Blocks.DEEPSLATE_COPPER_ORE);
    }
    private static boolean solidNatural(ServerLevel l,BlockPos q){
        return loaded(l,q)&&natural(l.getBlockState(q))&&l.getBlockState(q).isSolidRender(l,q)&&l.getFluidState(q).isEmpty();
    }
    private static boolean walkable(ServerLevel l,BlockPos q){
        return air(l,q)&&air(l,q.above())&&solidNatural(l,q.below());
    }
    private static boolean behindEveryone(ServerLevel l,BlockPos q){
        Vec3 at=Vec3.atCenterOf(q);
        for(ServerPlayer viewer:l.players()){
            if(!viewer.isAlive()||viewer.isSpectator())continue;
            Vec3 delta=at.subtract(viewer.getEyePosition());
            if(delta.lengthSqr()<16*16)return false;
            // Strict rear hemisphere regardless of wall occlusion. No ray traverses unloaded chunks.
            if(delta.lengthSqr()<96*96&&delta.normalize().dot(viewer.getLookAngle())>-.15)return false;
            BlockPos bed=viewer.getRespawnPosition();
            if(bed!=null&&viewer.getRespawnDimension().equals(l.dimension())&&bed.distSqr(q)<32*32)return false;
        }
        return true;
    }
    private static boolean suspicious(BlockState state){
        return state.hasBlockEntity()||state.is(BlockTags.PLANKS)||state.is(BlockTags.DOORS)||state.is(BlockTags.FENCES)
            ||state.getBlock() instanceof StairBlock||state.getBlock() instanceof SlabBlock
            ||state.is(Blocks.GLASS)||state.is(Blocks.GLASS_PANE)||state.is(Blocks.COBBLESTONE)
            ||state.is(Blocks.STONE_BRICKS)||state.is(Blocks.CRAFTING_TABLE)||state.is(Blocks.COBBLED_DEEPSLATE)||state.is(Blocks.DIRT_PATH)||state.is(Blocks.TORCH)||state.is(Blocks.WALL_TORCH)
            ||state.is(Blocks.FARMLAND)||state.is(Blocks.REDSTONE_WIRE)||state.is(Blocks.RAIL)
            ||state.is(Blocks.LADDER)||state.is(Blocks.WHEAT);
    }
    /** Inspect a bounded envelope, rejecting established work sites and untracked old builds conservatively. */
    private static boolean naturalEnvelope(ServerLevel l,Plan p){return naturalEnvelope(l,p,Set.of());}
    private static boolean naturalEnvelope(ServerLevel l,Plan p,Set<BlockPos> owned){
        int minX=p.anchor.getX(),maxX=minX,minY=p.anchor.getY(),maxY=minY,minZ=p.anchor.getZ(),maxZ=minZ;
        for(Edit e:p.edits.values()){
            BlockPos q=e.pos();minX=Math.min(minX,q.getX());maxX=Math.max(maxX,q.getX());
            minY=Math.min(minY,q.getY());maxY=Math.max(maxY,q.getY());minZ=Math.min(minZ,q.getZ());maxZ=Math.max(maxZ,q.getZ());
        }
        for(int x=minX-2;x<=maxX+2;x++)for(int z=minZ-2;z<=maxZ+2;z++)for(int y=minY-1;y<=maxY+1;y++){
            BlockPos at=new BlockPos(x,y,z);
            if(!loaded(l,at)||suspicious(l.getBlockState(at))&&!owned.contains(at))return false;
        }
        return true;
    }
    private static boolean safe(ServerLevel l,Ledger d,Plan p){return safe(l,d,p,Set.of());}
    private static boolean safe(ServerLevel l,Ledger d,Plan p,Set<BlockPos> owned){
        if((p.edits.isEmpty()&&p.drop.isEmpty())||owned.isEmpty()&&d.nearSite(p.anchor)||d.protectedAt(p.anchor)
                ||!loaded(l,p.anchor)||!behindEveryone(l,p.anchor)||!naturalEnvelope(l,p,owned))return false;
        if(!p.drop.isEmpty()&&!l.getEntitiesOfClass(Entity.class,new AABB(p.anchor).inflate(.4)).isEmpty())return false;
        for(Edit e:p.edits.values()){
            BlockPos q=e.pos();
            if(!loaded(l,q)||d.protectedAt(q)||!behindEveryone(l,q)||l.getBlockState(q)!=e.before()
                    ||e.before().hasBlockEntity()||!l.getFluidState(q).isEmpty()
                    ||!l.getEntitiesOfClass(Entity.class,new AABB(q).inflate(.15)).isEmpty())return false;
        }
        return true;
    }
    record NearEvidence(BlockPos anchor,BlockPos furnace){}
    static BlockPos tryPlace(ServerPlayer p,Kind kind){Plan plan=tryPlan(p,kind,false);return plan==null?null:plan.anchor;}
    static NearEvidence tryNearPlace(ServerPlayer p,Kind kind){Plan plan=tryPlan(p,kind,true);return plan==null?null:new NearEvidence(plan.anchor,plan.furnace);}
    private static Plan tryPlan(ServerPlayer p,Kind kind,boolean near){
        if(!p.isAlive()||p.isSpectator()||p.isSleeping()||!DreadDirector.slotFree())return null;
        ServerLevel l=p.serverLevel();
        if(!l.dimension().equals(Level.OVERWORLD))return null;
        Ledger d=ledger(l);if(d.saturated)return null;
        int probes=0;Vec3 look=p.getLookAngle();
        double heading=Math.atan2(look.z,look.x);
        for(int i=0;i<20&&probes<24;i++){
            double angle=heading+Math.PI+(l.random.nextDouble()-.5)*Math.PI*.85;
            double radius=near?17+l.random.nextInt(7):26+l.random.nextInt(29);
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            if(!loaded(l,base))continue;
            int top=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,base.getX(),base.getZ());
            int[] ys=kind.underground?new int[]{base.getY(),base.getY()-1,base.getY()+1,base.getY()-3,base.getY()+3}
                :new int[]{top,top+1,top-1,base.getY(),base.getY()+1};
            if(kind==Kind.BUILDER||kind==Kind.DROPPED_ITEMS||kind==Kind.EXPLORER)
                ys=new int[]{base.getY(),base.getY()+1,base.getY()-1,top,top+1};
            for(int y:ys){
                BlockPos q=new BlockPos(base.getX(),y,base.getZ());
                if(Math.abs(y-p.getBlockY())>18||!walkable(l,q)||d.protectedAt(q)||d.nearSite(q)||!behindEveryone(l,q))continue;
                if(kind!=Kind.BUILDER&&kind!=Kind.DROPPED_ITEMS&&kind!=Kind.EXPLORER&&underground(l,q)!=kind.underground)continue;
                if(++probes>24)return null;
                Plan plan=plan(l,q,kind);
                if(near&&plan!=null){
                    if(kind==Kind.FRESH_STUMP){
                        for(Edit edit:plan.edits.values())if(edit.before().is(BlockTags.LOGS)){
                            plan.drop=new ItemStack(edit.before().getBlock().asItem(),1+l.random.nextInt(2));break;
                        }
                    }else if(kind==Kind.WARM_FURNACE)plan.drop=new ItemStack(Items.STICK,1+l.random.nextInt(2));
                }
                if(plan!=null&&safe(l,d,plan)&&apply(l,plan)){
                    d.recordSite(plan.anchor);DreadDirector.recordDetail(l,"trace:"+kind.name());
                    DreadContinuity.evidence(l,plan.anchor,DreadRefinementRules.theme(kind));return plan;
                }
            }
        }
        return null;
    }
    /** Extend only an exact, unmodified camp recorded by NearMissSites, never a player build. */
    static List<BlockPos> extendNearCamp(ServerPlayer p,BlockPos bench,BlockPos furnace,List<BlockPos> previous){
        ServerLevel l=p.serverLevel();Ledger d=ledger(l);
        if(!DreadDirector.slotFree()||!loaded(l,bench)||!loaded(l,furnace)||d.protectedAt(bench)||d.protectedAt(furnace)
            ||!behindEveryone(l,bench)||!behindEveryone(l,furnace)
            ||!l.getBlockState(bench).is(Blocks.CRAFTING_TABLE)||!l.getBlockState(furnace).is(Blocks.FURNACE))return List.of();
        Set<BlockPos> owned=new HashSet<>();owned.add(bench);owned.add(furnace);
        for(BlockPos q:previous){
            if(!loaded(l,q)||d.protectedAt(q)||!l.getBlockState(q).is(Blocks.OAK_PLANKS))return List.of();
            owned.add(q);
        }
        Direction start=direction(l);
        for(int i=0;i<4;i++){
            Direction side=start;for(int k=0;k<i;k++)side=side.getClockWise();
            for(int distance=2;distance<=4;distance++){
                BlockPos a=bench.relative(side,distance),b=a.relative(side.getClockWise());
                if(owned.contains(a)||owned.contains(b)||!walkable(l,a)||!walkable(l,b))continue;
                Plan plan=new Plan(bench);
                if(!plan.place(l,a,Blocks.OAK_PLANKS.defaultBlockState())||!plan.place(l,b,Blocks.OAK_PLANKS.defaultBlockState())
                    ||!safe(l,d,plan,owned)||!apply(l,plan))continue;
                d.traces++;d.setDirty();DreadContinuity.evidence(l,bench,DreadRefinementRules.Theme.CAMP);return List.of(a,b);
            }
        }
        return List.of();
    }
    private static Direction direction(ServerLevel l){
        return new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}[l.random.nextInt(4)];
    }
    private static BlockPos at(BlockPos q,Direction dir,int x,int y,int z){
        return q.relative(dir,x).relative(dir.getClockWise(),z).above(y);
    }
    private static Plan plan(ServerLevel l,BlockPos q,Kind kind){
        Direction start=direction(l);
        for(int i=0;i<4;i++){
            Direction dir=start;
            for(int n=0;n<i;n++)dir=dir.getClockWise();
            Plan result=switch(kind){
                case LOGGER,REPLANTED_TREE,FRESH_STUMP -> tree(l,q,dir,kind);
                case ORE_WORK -> ore(l,q,dir);
                case CROPS -> crops(l,q,dir);
                case BUILDER,WARM_FURNACE -> camp(l,q,dir,kind==Kind.WARM_FURNACE);
                case BRIDGE -> bridgePlan(l,q,dir);
                case STAIRS -> stairsPlan(l,q,dir);
                case SHELTER -> building(l,q,dir,true);
                case UNFINISHED -> building(l,q,dir,false);
                case TUNNEL -> tunnel(l,q,dir);
                case PILLAR -> pillarPlan(l,q,dir);
                case DROPPED_ITEMS -> dropped(l,q);
                case EXPLORER -> torch(l,q,dir);
            };
            if(result!=null)return result;
        }
        return null;
    }
    private static Plan tree(ServerLevel l,BlockPos q,Direction dir,Kind kind){
        for(int r=1;r<=3;r++){
            BlockPos base=q.relative(dir,r);
            if(!loaded(l,base)||!loaded(l,base.below())||!soil(l.getBlockState(base.below())))continue;
            BlockState trunk=l.getBlockState(base);
            BlockState sapling=sapling(trunk);
            var origin=PresenceMemory.get(l).woodOrigin();
            if(sapling==null||!origin.naturalLog(l,base))continue;
            List<BlockPos> logs=new ArrayList<>();
            for(int y=1;y<=6;y++){
                BlockPos part=base.above(y);
                if(!loaded(l,part))break;
                if(!l.getBlockState(part).is(trunk.getBlock())||origin.placed(l,part))break;
                logs.add(part);
            }
            if(logs.size()<2)continue;
            if(kind==Kind.FRESH_STUMP&&(!loaded(l,base.above(logs.size()+1))||l.getBlockState(base.above(logs.size()+1)).is(BlockTags.LOGS)))continue;
            if(kind==Kind.REPLANTED_TREE&&logs.size()<3)continue;
            Plan p=new Plan(q);
            int count=kind==Kind.LOGGER?1:kind==Kind.REPLANTED_TREE?Math.min(3,logs.size()):logs.size();
            boolean ok=true;
            for(int i=0;i<count;i++)ok&=p.change(l,logs.get(i),Blocks.AIR.defaultBlockState());
            if(!ok)continue;
            if(kind==Kind.REPLANTED_TREE){
                boolean planted=false;
                for(Direction side:Direction.Plane.HORIZONTAL){
                    BlockPos plant=base.relative(side,2);
                    if(loaded(l,plant.below())&&soil(l.getBlockState(plant.below()))&&air(l,plant)&&air(l,plant.above())
                            &&sapling.canSurvive(l,plant)&&p.place(l,plant,sapling)){planted=true;break;}
                }
                if(!planted)continue;
            }
            return p;
        }
        return null;
    }
    private static BlockState sapling(BlockState log){
        if(log.is(Blocks.OAK_LOG))return Blocks.OAK_SAPLING.defaultBlockState();
        if(log.is(Blocks.BIRCH_LOG))return Blocks.BIRCH_SAPLING.defaultBlockState();
        if(log.is(Blocks.SPRUCE_LOG))return Blocks.SPRUCE_SAPLING.defaultBlockState();
        if(log.is(Blocks.ACACIA_LOG))return Blocks.ACACIA_SAPLING.defaultBlockState();
        if(log.is(Blocks.JUNGLE_LOG))return Blocks.JUNGLE_SAPLING.defaultBlockState();
        if(log.is(Blocks.CHERRY_LOG))return Blocks.CHERRY_SAPLING.defaultBlockState();
        return null;
    }
    private static Plan ore(ServerLevel l,BlockPos q,Direction dir){
        for(int dy=0;dy<=1;dy++){
            BlockPos target=q.relative(dir).above(dy);
            if(!loaded(l,target)||!commonOre(l.getBlockState(target)))continue;
            boolean vein=false,safe=true;
            for(Direction side:Direction.values()){
                BlockPos other=target.relative(side);
                if(!loaded(l,other)||!l.getFluidState(other).isEmpty()) {safe=false;break;}
                if(side==dir.getOpposite())continue;
                BlockState s=l.getBlockState(other);
                vein|=commonOre(s);
                if(!(rock(s)||commonOre(s))||!s.isSolidRender(l,other)){safe=false;break;}
            }
            Plan p=new Plan(q);
            if(safe&&vein&&p.change(l,target,Blocks.AIR.defaultBlockState()))return p;
        }
        return null;
    }
    private static Plan crops(ServerLevel l,BlockPos q,Direction dir){
        Plan p=new Plan(q);
        for(int x=0;x<2;x++)for(int z=0;z<2;z++){
            BlockPos plant=at(q,dir,x,0,z),floor=plant.below();
            if(!walkable(l,plant)||!soil(l.getBlockState(floor)))return null;
            boolean water=false;
            for(int dx=-4;dx<=4&&!water;dx++)for(int dz=-4;dz<=4;dz++){
                BlockPos s=floor.offset(dx,0,dz);
                if(loaded(l,s)&&l.getFluidState(s).is(FluidTags.WATER)){water=true;break;}
            }
            if(!water)return null;
            if(!p.change(l,floor,Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7))
                    ||!p.place(l,plant,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,1+l.random.nextInt(5))))return null;
        }
        return p;
    }
    private static Plan camp(ServerLevel l,BlockPos q,Direction dir,boolean warm){
        Plan p=new Plan(q);
        BlockPos furnace=q.relative(dir);
        if(!walkable(l,furnace)||!p.place(l,q,Blocks.CRAFTING_TABLE.defaultBlockState()))return null;
        BlockState state=Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,dir.getOpposite());
        if(!p.place(l,furnace,state))return null;
        p.furnace=furnace;p.warm=warm;return p;
    }
    private static Plan bridgePlan(ServerLevel l,BlockPos q,Direction dir){
        int gap=0;
        for(int i=1;i<=6;i++){
            BlockPos cell=q.relative(dir,i),below=cell.below();
            if(!air(l,cell)||!air(l,cell.above())||!loaded(l,below))return null;
            if(l.getFluidState(below).is(FluidTags.WATER)){
                if(i>5)return null;
                gap++;continue;
            }
            if(i!=gap+1||gap<2||!solidNatural(l,below))return null;
            Plan p=new Plan(q);
            for(Cell c:bridge(gap))if(!p.place(l,at(q,dir,c.x(),c.y(),c.z()),Blocks.OAK_PLANKS.defaultBlockState()))return null;
            return p;
        }
        return null;
    }
    private static Plan stairsPlan(ServerLevel l,BlockPos q,Direction dir){
        for(int rise=4;rise>=2;rise--){
            Plan p=new Plan(q);boolean ok=true;
            for(Cell c:stairs(rise)){
                BlockPos cell=at(q,dir,c.x(),c.y(),c.z());
                if(!walkable(l,cell)||!air(l,cell.above(2))||!solidNatural(l,cell.relative(dir))){ok=false;break;}
                BlockState stair=Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,dir);
                if(!p.place(l,cell,stair)){ok=false;break;}
            }
            if(ok&&walkable(l,at(q,dir,rise,rise,0)))return p;
        }
        return null;
    }
    private static Plan building(ServerLevel l,BlockPos q,Direction dir,boolean full){
        Plan p=new Plan(q);
        List<Cell> shape=full?shelter():unfinished(3+l.random.nextInt(3));
        // Verify the entire usable interior, not only the wall cells.
        int width=full?4:5;
        for(int x=0;x<width;x++)for(int z=0;z<3;z++){
            BlockPos floor=at(q,dir,x,0,z);
            if(!walkable(l,floor)||!air(l,floor.above(2)))return null;
        }
        BlockState wall=l.random.nextBoolean()?Blocks.DIRT.defaultBlockState():Blocks.OAK_PLANKS.defaultBlockState();
        for(Cell cell:shape){
            BlockPos pos=at(q,dir,cell.x(),cell.y(),cell.z());
            if(!p.place(l,pos,wall))return null;
        }
        return p;
    }
    private static Plan pillarPlan(ServerLevel l,BlockPos q,Direction dir){
        int height=3+l.random.nextInt(3);
        for(int y=0;y<height-1;y++)if(!solidNatural(l,q.relative(dir).above(y)))return null;
        Plan p=new Plan(q);
        for(Cell cell:pillar(height))if(!p.place(l,at(q,dir,cell.x(),cell.y(),cell.z()),Blocks.DIRT.defaultBlockState()))return null;
        return p;
    }
    private static Plan tunnel(ServerLevel l,BlockPos q,Direction dir){
        int length=2+l.random.nextInt(2);
        Set<BlockPos> passage=new HashSet<>();
        for(int i=1;i<=length;i++)for(int y=0;y<2;y++)passage.add(q.relative(dir,i).above(y));
        // No fluid, build, exposed void, ore, or second opening anywhere in the carved envelope.
        for(BlockPos part:passage){
            if(!loaded(l,part)||!rock(l.getBlockState(part)))return null;
            for(Direction side:Direction.values()){
                BlockPos n=part.relative(side);
                if(passage.contains(n)||n.equals(q)||n.equals(q.above()))continue;
                if(!loaded(l,n)||!rock(l.getBlockState(n))||!l.getFluidState(n).isEmpty()||!l.getBlockState(n).isSolidRender(l,n))return null;
            }
        }
        Plan p=new Plan(q);
        for(int i=1;i<=length;i++)for(int y=0;y<2;y++){
            BlockPos part=q.relative(dir,i).above(y);
            BlockState after=i==length&&y==0?Blocks.TORCH.defaultBlockState():Blocks.AIR.defaultBlockState();
            if(!p.change(l,part,after))return null;
        }
        return p;
    }
    private static Plan dropped(ServerLevel l,BlockPos q){
        Plan p=new Plan(q);
        p.drop=new ItemStack(switch(l.random.nextInt(4)){
            case 0->Items.STICK;case 1->Items.COBBLESTONE;case 2->Items.DIRT;default->Items.OAK_PLANKS;
        },1+l.random.nextInt(3));
        return p;
    }
    private static Plan torch(ServerLevel l,BlockPos q,Direction dir){
        Plan p=new Plan(q);
        if(!p.place(l,q,Blocks.TORCH.defaultBlockState())||!Blocks.TORCH.defaultBlockState().canSurvive(l,q))return null;
        BlockPos second=q.relative(dir,3);
        if(walkable(l,second)&&l.random.nextInt(4)==0)p.place(l,second,Blocks.TORCH.defaultBlockState());
        return p;
    }
    private static boolean apply(ServerLevel l,Plan p){
        List<Edit> applied=new ArrayList<>();
        for(Edit e:p.edits.values()){
            if(!l.setBlockAndUpdate(e.pos(),e.after())){rollback(l,applied);return false;}
            applied.add(e);
        }
        // Shape updates (stairs, hydrated farmland) can legitimately alter properties but not the block type.
        for(Edit e:applied)if(!l.getBlockState(e.pos()).is(e.after().getBlock())){
            rollback(l,applied);return false;
        }
        if(p.furnace!=null){
            if(!(l.getBlockEntity(p.furnace) instanceof FurnaceBlockEntity furnace)){
                rollback(l,applied);return false;
            }
            if(p.warm){
                // Vanilla furnace ticks handle its real fuel, active light, output and cooking time.
                furnace.setItem(0,new ItemStack(Items.RAW_COPPER,3+l.random.nextInt(3)));
                furnace.setItem(1,new ItemStack(Items.COAL,1+l.random.nextInt(2)));
                furnace.setChanged();
            }else{
                furnace.setItem(1,new ItemStack(Items.COAL,1));
                furnace.setItem(2,new ItemStack(Items.COPPER_INGOT,1));
                furnace.setChanged();
            }
        }
        if(!p.drop.isEmpty()){
            Vec3 a=Vec3.atBottomCenterOf(p.anchor);
            ItemEntity item=new ItemEntity(l,a.x,a.y+.2,a.z,p.drop);
            item.setDeltaMovement(Vec3.ZERO);
            if(!l.addFreshEntity(item)){item.discard();rollback(l,applied);return false;}
        }
        return true;
    }
    private static void rollback(ServerLevel l,List<Edit> applied){
        for(int i=applied.size()-1;i>=0;i--){
            Edit e=applied.get(i);
            if(loaded(l,e.pos()))l.setBlockAndUpdate(e.pos(),e.before());
        }
    }
}
