package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Environmental evidence and short specialized scenes, independent of the Pursuer. */
public final class OtherManifestations {
    private OtherManifestations(){}
    public enum Profile {
        LOGGER(2,160,Items.WOODEN_AXE,true),
        MINER(3,180,Items.STONE_PICKAXE,true),
        BUILDER(2,180,Items.CRAFTING_TABLE,true),
        EXPLORER(2,220,Items.TORCH,true),
        WATCHER(2,150,null,false),
        PASSIVE_STILL(2,100,null,false), PASSIVE_WALK(2,100,null,false),
        INTRUDER(5,160,null,false),
        NEAR_DOOR(3,24,null,false), NEAR_TREE(3,20,null,false), NEAR_TUNNEL(3,26,null,false),
        DOOR(3,0,null,true),
        REPLANTED_TREE(2,0,null,true), FRESH_STUMP(3,0,null,true),
        ORE_WORK(3,0,null,true), CROPS(3,0,null,true), BRIDGE(3,0,null,true),
        STAIRS(3,0,null,true), SHELTER(3,0,null,true), TUNNEL(4,0,null,true),
        PILLAR(2,0,null,true), WARM_FURNACE(3,0,null,true),
        DROPPED_ITEMS(2,0,null,true), UNFINISHED(3,0,null,true);
        final int day,duration; final Item tool; final boolean trace;
        Profile(int day,int duration,Item tool,boolean trace){this.day=day;this.duration=duration;this.tool=tool;this.trace=trace;}
        boolean leavesTrace(){return trace;}
        boolean traceOnly(){return trace&&duration==0;}
        boolean passive(){return this==PASSIVE_STILL||this==PASSIVE_WALK;}
        boolean nearMiss(){return this==NEAR_DOOR||this==NEAR_TREE||this==NEAR_TUNNEL;}
        int duration(){return duration;}
        Item tool(){return tool;}
    }
    record Change(BlockPos pos,BlockState before,BlockState after){}
    record Scene(Profile profile,Vec3 stand,BlockPos target,List<Change> changes){}
    private static final class Ledger extends SavedData {
        long traceCount,actorCount;
        String lastTrace="",lastActor="";
        BlockPos lastSite;
        static Ledger load(CompoundTag t,HolderLookup.Provider r){
            Ledger l=new Ledger();
            l.traceCount=t.getLong("TraceCount");l.actorCount=t.getLong("ActorCount");
            l.lastTrace=t.getString("LastTrace");l.lastActor=t.getString("LastActor");
            if(t.contains("LastSite"))l.lastSite=BlockPos.of(t.getLong("LastSite"));
            return l;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider r){
            t.putLong("TraceCount",traceCount);t.putLong("ActorCount",actorCount);
            t.putString("LastTrace",lastTrace);t.putString("LastActor",lastActor);
            if(lastSite!=null)t.putLong("LastSite",lastSite.asLong());
            return t;
        }
        void record(Scene s,boolean actor){
            if(actor){actorCount++;lastActor=s.profile().name();}
            else{traceCount++;lastTrace=s.profile().name();lastSite=s.target();}
            setDirty();
        }
    }
    private static Ledger ledger(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ledger::new,Ledger::load,null),"wty_other_manifestations");
    }
    private static boolean eligible(ServerPlayer p){
        return p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!p.isSleeping()&&p.serverLevel().dimension().equals(Level.OVERWORLD);
    }
    static String status(ServerLevel l){
        Ledger d=ledger(l);var mob=ManifestationController.ambientBody();
        return "Other | physical="+(mob==null?"none":mob.manifestationProfile())+" | traces="+d.traceCount+
            " | scenes="+d.actorCount+" | last trace="+d.lastTrace+" | last actor="+d.lastActor+
            " | "+AlmostHuman.status(l)+" | "+DreadDirector.status(l);
    }
    /** DREAD selects context-sensitive human evidence; no background actor. */
    static boolean tryTrace(ServerPlayer p){return tryTrace(p,null);}
    static boolean tryTrace(ServerPlayer p,DreadContinuity.Thread thread){
        if(!eligible(p)||!DreadDirector.slotFree())return false;
        ServerLevel l=p.serverLevel();Ledger d=ledger(l);
        long day=PursuerAdaptation.day(l);
        // Familiar door anomalies now belong to False Comfort (client-only, no real door edits).
        // The explicit legacy trace-door command remains available for testing.
        var options=AlmostHumanRules.options(day,AlmostHuman.underground(l,p.blockPosition()),d.lastTrace,k->DreadDirector.detailWeight(l,"trace:"+k.name(),12)*(thread!=null&&DreadRefinementRules.theme(k)==thread.theme()?2:1),l.random::nextInt);
        for(var kind:options)if(test(p,Profile.valueOf(kind.name()),false)){
            if(thread!=null&&DreadRefinementRules.theme(kind)==thread.theme()&&d.lastSite!=null&&d.lastSite.distSqr(thread.pos())<=64*64)DreadContinuity.used(l,thread);
            return true;
        }
        return false;
    }
    /** No automatic work scene: a quiet silhouette only, gone before it can be examined. */
    static boolean tryGlimpse(ServerPlayer p){return tryGlimpse(p,null);}
    static boolean tryGlimpse(ServerPlayer p,DreadContinuity.Thread thread){
        if(!eligible(p)||!DreadDirector.slotFree())return false;
        ServerLevel l=p.serverLevel();var styles=List.of(Profile.PASSIVE_STILL,Profile.PASSIVE_WALK);
        Profile kind=styles.get(DreadRefinementRules.weightedIndex(styles,k->DreadDirector.detailWeight(l,"glimpse:"+k.name(),12),l.random::nextInt));
        boolean ok=test(p,kind,true,thread==null?null:thread.pos());
        if(!ok&&thread!=null)return test(p,kind,true,null);
        if(ok&&thread!=null)DreadContinuity.used(l,thread);
        return ok;
    }
    static boolean test(ServerPlayer p,Profile profile,boolean actor){return test(p,profile,actor,null);}
    private static boolean test(ServerPlayer p,Profile profile,boolean actor,BlockPos hint){
        if(!DreadDirector.slotFree()||!actor&&!profile.leavesTrace())return false;
        ServerLevel l=p.serverLevel();
        if(profile==Profile.DOOR)return !actor&&quietDoor(p);
        if(!actor){
            // Legacy miner command now uses the safe exposed common-ore variant.
            AlmostHumanRules.Kind kind=AlmostHumanRules.Kind.valueOf(profile==Profile.MINER?"ORE_WORK":profile.name());
            BlockPos site=AlmostHuman.tryPlace(p,kind);
            if(site==null)return false;
            ledger(l).record(new Scene(Profile.valueOf(kind.name()),Vec3.atBottomCenterOf(site),site,List.of()),false);
            OtherPresenceConfig.log("ALMOST HUMAN "+kind+" @ "+site.toShortString());
            return true;
        }
        if(profile.traceOnly())return false;
        Scene scene=profile.passive()?passiveScene(p,profile,hint):profile.nearMiss()?nearScene(p,profile):find(p,profile,actor);
        if(scene==null)return false;
        OtherPresenceEntity mob=EncounterEntities.OTHER.create(l);
        if(mob==null)return false;
        Vec3 at=scene.stand();
        mob.moveTo(at.x,at.y,at.z,l.random.nextFloat()*360,0);
        if(!l.noCollision(mob,mob.getBoundingBox())||!peripheralSpawn(l,p,at)){
            mob.discard();return false;
        }
        mob.configureManifestation(p,scene);
        if(!l.addFreshEntity(mob)||!ManifestationController.owns(mob)){mob.discard();return false;}
        ledger(l).record(scene,true);if(profile.passive())DreadDirector.recordDetail(l,"glimpse:"+profile.name());
        OtherPresenceConfig.log("MANIFESTATION "+profile+" @ "+scene.target());
        return true;
    }
    /** Close an existing unpowered wooden door near the respawn point.
     * Never open an entrance to threats, touch redstone or move a door in anyone's view. */
    private static boolean quietDoor(ServerPlayer p){
        ServerLevel l=p.serverLevel();
        BlockPos bed=p.getRespawnPosition();
        if(bed==null||!p.getRespawnDimension().equals(l.dimension())||!l.hasChunkAt(bed)
                ||p.distanceToSqr(Vec3.atCenterOf(bed))>36*36)return false;
        var door=net.minecraft.world.level.block.DoorBlock.OPEN;
        var powered=net.minecraft.world.level.block.DoorBlock.POWERED;
        var half=net.minecraft.world.level.block.DoorBlock.HALF;
        for(BlockPos sample:BlockPos.betweenClosed(bed.offset(-6,-2,-6),bed.offset(6,3,6))){
            BlockPos q=sample.immutable(),upper=q.above();
            if(!l.hasChunkAt(q)||!l.hasChunkAt(upper)||!l.getWorldBorder().isWithinBounds(q)||!l.getWorldBorder().isWithinBounds(upper))continue;
            BlockState state=l.getBlockState(q),top=l.getBlockState(upper);
            if(!state.is(BlockTags.WOODEN_DOORS)||!state.hasProperty(half)||!state.hasProperty(door)||!state.hasProperty(powered)
                    ||state.getValue(half)!=net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                    ||!state.getValue(door)||state.getValue(powered)||!top.is(state.getBlock())||!top.getValue(door)
                    ||top.getValue(powered)||top.getValue(half)!=net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER
                    ||l.hasNeighborSignal(q)||l.hasNeighborSignal(upper))continue;
            Vec3 at=Vec3.atBottomCenterOf(q);
            if(!OtherPresenceEvents.outsideView(l,at,p)||!OtherPresenceEvents.outsideView(l,Vec3.atBottomCenterOf(upper),p))continue;
            if(!l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new AABB(q).expandTowards(0,1,0).inflate(1)).isEmpty())continue;
            if(!l.setBlockAndUpdate(q,state.setValue(door,false)))continue;
            // Vanilla neighbor updates synchronize the other half; also check for a stale half.
            var after=l.getBlockState(upper);
            if(after.is(state.getBlock())&&after.getValue(door))l.setBlockAndUpdate(upper,after.setValue(door,false));
            ledger(l).record(new Scene(Profile.DOOR,at,q,List.of()),false);
            OtherPresenceConfig.log("TRACE DOOR @ "+q);
            return true;
        }
        return false;
    }
    private static boolean visibleSample(ServerLevel level,ServerPlayer p,Vec3 point){
        return level.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(),point,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,p)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    static boolean peripheralView(ServerLevel level,ServerPlayer p,Vec3 at){
        Vec3 point=at.add(0,1.5,0);
        Vec3 delta=point.subtract(p.getEyePosition());
        return delta.lengthSqr()>1&&PresenceRules.manifestationPeripheral(delta.normalize().dot(p.getLookAngle()))
                &&visibleSample(level,p,point);
    }
    private static boolean peripheralSpawn(ServerLevel level,ServerPlayer subject,Vec3 at){
        if(!peripheralView(level,subject,at))return false;
        for(ServerPlayer viewer:level.players()){
            if(viewer==subject||!viewer.isAlive()||viewer.isSpectator())continue;
            Vec3 point=at.add(0,1.5,0),delta=point.subtract(viewer.getEyePosition());
            if(delta.lengthSqr()<16)return false;
            if(delta.lengthSqr()<64*64&&PresenceRules.manifestationDirect(delta.normalize().dot(viewer.getLookAngle()))
                    &&visibleSample(level,viewer,point))return false;
        }
        return true;
    }
    /** Far-away ordinary posture or a short sideways walk. Never follows or faces the player. */
    private static Scene passiveScene(ServerPlayer p,Profile profile,BlockPos hint){
        if(!eligible(p))return null;
        ServerLevel l=p.serverLevel();Vec3 f=p.getLookAngle();
        double heading=Math.atan2(f.z,f.x);
        for(int i=0;i<28;i++){
            double a=heading+(i%2==0?1:-1)*Math.toRadians(36+l.random.nextDouble()*13);
            double radius=28+l.random.nextInt(19);
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(a)*radius,0,Math.sin(a)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,4,-4,7,-7}){
                BlockPos q=base.above(dy);Vec3 at=Vec3.atBottomCenterOf(q);
                if(hint!=null&&hint.distSqr(q)>28*28||!l.getWorldBorder().isWithinBounds(q)||!OtherPresenceEvents.validGround(l,q)
                    ||!l.getFluidState(q).isEmpty()||!peripheralSpawn(l,p,at))continue;
                if(profile==Profile.PASSIVE_STILL){
                    // The target determines facing, not gaze at the subject.
                    Direction side=new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}[l.random.nextInt(4)];
                    BlockPos facing=q.relative(side,3);
                    if(p.distanceToSqr(Vec3.atCenterOf(facing))<p.distanceToSqr(at))continue;
                    return new Scene(profile,at,facing,List.of());
                }
                for(Direction side:Direction.Plane.HORIZONTAL){
                    BlockPos end=q.relative(side,3);boolean safe=true;
                    for(int step=1;step<=3;step++){
                        BlockPos cell=q.relative(side,step);
                        if(!OtherPresenceEvents.validGround(l,cell)||!l.getWorldBorder().isWithinBounds(cell)||!l.getFluidState(cell).isEmpty()){safe=false;break;}
                    }
                    if(safe&&p.distanceToSqr(Vec3.atCenterOf(end))>=p.distanceToSqr(at))return new Scene(profile,at,end,List.of());
                }
            }
        }
        return null;
    }
    /** A peripheral silhouette takes one short route behind an actual occluder. */
    private static Scene nearScene(ServerPlayer p,Profile profile){
        if(!eligible(p))return null;
        ServerLevel l=p.serverLevel();Vec3 f=p.getLookAngle();
        double heading=Math.atan2(f.z,f.x);
        for(int i=0;i<36;i++){
            double a=heading+(i%2==0?1:-1)*Math.toRadians(36+l.random.nextDouble()*15);
            double radius=12+l.random.nextInt(15);
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(a)*radius,0,Math.sin(a)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                BlockPos q=base.above(dy);Vec3 at=Vec3.atBottomCenterOf(q);
                if(!l.getWorldBorder().isWithinBounds(q)||!OtherPresenceEvents.validGround(l,q)||!peripheralSpawn(l,p,at))continue;
                for(Direction dir:Direction.Plane.HORIZONTAL){
                    BlockPos one=q.relative(dir),end=one.relative(dir);
                    if(!OtherPresenceEvents.validGround(l,one)||!OtherPresenceEvents.validGround(l,end)
                        ||!l.getWorldBorder().isWithinBounds(end)||!l.getFluidState(one).isEmpty()||!l.getFluidState(end).isEmpty())continue;
                    boolean landmark=false;
                    for(Direction side:Direction.Plane.HORIZONTAL){
                        for(BlockPos test:List.of(q.relative(side),one.relative(side),end.relative(side))){
                            if(!l.hasChunkAt(test)||!l.hasChunkAt(test.above()))continue;
                            var block=l.getBlockState(test);
                            if(profile==Profile.NEAR_DOOR)landmark|=block.is(BlockTags.WOODEN_DOORS);
                            else if(profile==Profile.NEAR_TREE)landmark|=block.is(BlockTags.LOGS)&&l.getBlockState(test.above()).is(BlockTags.LOGS);
                            else landmark|=block.isSolidRender(l,test)&&l.getBlockState(test.above()).isSolidRender(l,test.above())
                                &&l.hasChunkAt(one.above(2))&&l.getBlockState(one.above(2)).isSolidRender(l,one.above(2));
                        }
                    }
                    if(!landmark||visibleSample(l,p,Vec3.atBottomCenterOf(end).add(0,1.5,0)))continue;
                    return new Scene(profile,at,end,List.of());
                }
            }
        }
        return null;
    }
    private static Scene find(ServerPlayer p,Profile profile,boolean actor){
        ServerLevel l=p.serverLevel();Vec3 center=p.position();
        int min=24,max=38;
        if(profile==Profile.INTRUDER){
            BlockPos bed=p.getRespawnPosition();
            if(bed==null||!p.getRespawnDimension().equals(l.dimension())||!l.hasChunkAt(bed)
                    ||p.distanceToSqr(Vec3.atCenterOf(bed))>44*44)return null;
            center=Vec3.atBottomCenterOf(bed);min=3;max=9;
        }
        double start=l.random.nextDouble()*Math.PI*2;
        Vec3 forward=p.getLookAngle();
        double heading=Math.atan2(forward.z,forward.x);
        for(int i=0;i<(actor?24:18);i++){
            // Deliberately sample both sides of the player's gaze; intruder must remain near the bed.
            double angle=actor&&profile!=Profile.INTRUDER
                ?heading+(i%2==0?1:-1)*Math.toRadians(36+(i/2)%6*3+l.random.nextDouble()*2)
                :start+i*2.399963;
            int radius=min+l.random.nextInt(max-min+1);
            BlockPos base=BlockPos.containing(center.add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,4,-4,7,-7}){
                BlockPos q=base.above(dy);
                if(!l.getWorldBorder().isWithinBounds(q)||!OtherPresenceEvents.validGround(l,q))continue;
                Vec3 at=Vec3.atBottomCenterOf(q);
                if(p.distanceToSqr(at)<8*8||p.distanceToSqr(at)>60*60||!(actor?peripheralSpawn(l,p,at):OtherPresenceEvents.outsideView(l,at,p)))continue;
                AABB box=new AABB(at.x-.31,at.y,at.z-.31,at.x+.31,at.y+1.95,at.z+.31);
                if(!l.noCollision(box)||l.containsAnyLiquid(box))continue;
                if(l.getBlockState(q.below()).is(Blocks.MAGMA_BLOCK))continue;
                if(!profile.leavesTrace())return new Scene(profile,at,q,List.of());
                if(!naturalArea(l,q))continue;
                // Do not cluster traces at a single familiar site.
                if(!actor&&ledger(l).lastSite!=null&&q.distSqr(ledger(l).lastSite)<18*18)continue;
                Scene scene=worksite(l,profile,q,at);
                if(scene==null||!safeChanges(l,scene)||!actor&&!hiddenChanges(l,scene,p))continue;
                return scene;
            }
        }
        return null;
    }
    private static boolean naturalGround(BlockState s){
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.PODZOL)
            ||s.is(Blocks.STONE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.MOSS_BLOCK)||s.is(Blocks.GRAVEL)
            ||s.is(Blocks.SAND)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.MYCELIUM);
    }
    private static boolean naturalArea(ServerLevel l,BlockPos center){
        if(!l.hasChunkAt(center.below())||!naturalGround(l.getBlockState(center.below())))return false;
        // Conservative heuristic: reject nearby furniture, glass, placed flooring and shelters.
        // There is no perfect provenance marker for vanilla blocks in old worlds.
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=-1;y<=2;y++){
            BlockPos pos=center.offset(x,y,z);
            if(!l.hasChunkAt(pos))return false;
            BlockState s=l.getBlockState(pos);
            if(s.hasBlockEntity()||s.is(BlockTags.PLANKS)||s.is(BlockTags.DOORS)||s.is(BlockTags.FENCES)
                    ||s.is(Blocks.GLASS)||s.is(Blocks.GLASS_PANE)||s.is(Blocks.COBBLESTONE)
                    ||s.is(Blocks.STONE_BRICKS)||s.is(Blocks.TORCH)||s.is(Blocks.WALL_TORCH))return false;
        }
        return true;
    }
    private static Scene worksite(ServerLevel l,Profile profile,BlockPos q,Vec3 at){
        for(Direction dir:Direction.Plane.HORIZONTAL){
            BlockPos target=q.relative(dir);
            if(!l.hasChunkAt(target)||!l.hasChunkAt(target.above())||!l.hasChunkAt(target.below()))continue;
            if(profile==Profile.LOGGER){
                // Cut the lower visible trunk above a stump, only if a leafy trunk exists.
                BlockPos log=target.above();
                if(!l.getBlockState(target).is(BlockTags.LOGS)||!l.getBlockState(log).is(BlockTags.LOGS))continue;
                boolean leaves=false;
                for(int dx=-2;dx<=2&&!leaves;dx++)for(int dz=-2;dz<=2&&!leaves;dz++)for(int dy=2;dy<=6;dy++){
                    BlockPos test=target.offset(dx,dy,dz);
                    if(l.hasChunkAt(test)){var leaf=l.getBlockState(test);if(leaf.is(BlockTags.LEAVES)&&leaf.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)&&!leaf.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)){leaves=true;break;}}
                }
                if(leaves&&l.canSeeSky(log.above(7)))return new Scene(profile,at,log,List.of(new Change(log,l.getBlockState(log),Blocks.AIR.defaultBlockState())));
            }else if(profile==Profile.MINER){
                BlockState stone=l.getBlockState(target);
                if(!stone.is(Blocks.STONE)&&!stone.is(Blocks.DEEPSLATE))continue;
                boolean dry=true;
                for(Direction side:Direction.values())if(!l.hasChunkAt(target.relative(side))||!l.getFluidState(target.relative(side)).isEmpty())dry=false;
                if(dry)return new Scene(profile,at,target,List.of(new Change(target,stone,Blocks.AIR.defaultBlockState())));
            }else if(profile==Profile.BUILDER){
                if(!placement(l,target))continue;
                List<Change> changes=new ArrayList<>();
                changes.add(new Change(target,l.getBlockState(target),Blocks.CRAFTING_TABLE.defaultBlockState()));
                // Occasionally a modest abandoned camp: a bench, furnace and a low U-shaped wall.
                BlockPos a=target.relative(dir),b=a.relative(dir.getClockWise()),c=a.relative(dir.getCounterClockWise());
                BlockPos furnace=target.relative(dir.getClockWise());
                if(placement(l,a)&&placement(l,b)&&placement(l,c)&&placement(l,furnace)){
                    changes.add(new Change(a,l.getBlockState(a),Blocks.OAK_PLANKS.defaultBlockState()));
                    changes.add(new Change(b,l.getBlockState(b),Blocks.OAK_PLANKS.defaultBlockState()));
                    changes.add(new Change(c,l.getBlockState(c),Blocks.OAK_PLANKS.defaultBlockState()));
                    if(l.random.nextBoolean())changes.add(new Change(furnace,l.getBlockState(furnace),Blocks.FURNACE.defaultBlockState()));
                }
                return new Scene(profile,at,target,List.copyOf(changes));
            }else if(profile==Profile.EXPLORER){
                if(!placement(l,target)||!Blocks.TORCH.defaultBlockState().canSurvive(l,target))continue;
                return new Scene(profile,at,target,List.of(new Change(target,l.getBlockState(target),Blocks.TORCH.defaultBlockState())));
            }
        }
        return null;
    }
    private static boolean placement(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.hasChunkAt(p.below())&&l.getBlockState(p).isAir()&&naturalGround(l.getBlockState(p.below()))
                &&l.getBlockState(p.below()).isSolidRender(l,p.below());
    }
    private static boolean safeChanges(ServerLevel l,Scene scene){
        for(Change c:scene.changes()){
            if(!l.hasChunkAt(c.pos())||!l.getWorldBorder().isWithinBounds(c.pos())||l.getBlockState(c.pos())!=c.before()
                    ||c.before().hasBlockEntity()||!l.getFluidState(c.pos()).isEmpty())return false;
            if(!c.after().isAir()&&(!placement(l,c.pos())||!l.noCollision(new AABB(c.pos()))))return false;
            for(ServerPlayer p:l.players()){
                if(p.isAlive()&&!p.isSpectator()&&p.distanceToSqr(Vec3.atCenterOf(c.pos()))<16)return false;
                BlockPos bed=p.getRespawnPosition();
                if(bed!=null&&p.getRespawnDimension().equals(l.dimension())&&bed.distSqr(c.pos())<32*32)return false;
            }
        }
        return true;
    }
    private static boolean hiddenChanges(ServerLevel l,Scene s,ServerPlayer p){
        for(Change c:s.changes())if(!OtherPresenceEvents.outsideView(l,Vec3.atBottomCenterOf(c.pos()),p))return false;
        return true;
    }
    private static boolean apply(ServerLevel l,Scene s,boolean hidden,ServerPlayer p){
        if(s.changes().isEmpty()||!naturalArea(l,BlockPos.containing(s.stand()))||!safeChanges(l,s)||hidden&&!hiddenChanges(l,s,p))return false;
        for(Change c:s.changes()){
            if(c.after().isAir())l.destroyBlock(c.pos(),false);
            else l.setBlockAndUpdate(c.pos(),c.after());
        }
        return true;
    }
    static void completeScene(ServerLevel l,OtherPresenceEntity mob,Scene scene){
        if(mob.distanceToSqr(Vec3.atCenterOf(scene.target()))>9)return;
        if(apply(l,scene,false,null)){
            ledger(l).record(scene,false);
            OtherPresenceConfig.log("MANIFESTATION left evidence "+scene.profile());
        }
    }
}
