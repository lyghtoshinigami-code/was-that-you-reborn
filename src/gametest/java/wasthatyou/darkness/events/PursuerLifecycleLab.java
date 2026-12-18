package wasthatyou.darkness.events;

import java.util.Locale;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import wasthatyou.darkness.FunctionalDynamicLight;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import wasthatyou.lab.mixin.EvidenceProbe;
import static net.minecraft.world.level.block.Blocks.*;

/** Separate batches are essential: the manifestation controller permits one body at a time. */
public final class PursuerLifecycleLab implements FabricGameTest {
    private GameTestHelper test;
    private ServerLevel level;
    private Vec3 start;
    private ListeningEntity mob;
    private int firstSweep=-1, still, maxStill;
    private boolean stood, reached;
    private Vec3 sound, previous;
    private double walked;
    private float health;

    private void arena(GameTestHelper helper){
        test=helper;
        level=test.getLevel();
        test.setNight();
        start=Vec3.atLowerCornerOf(test.absolutePos(new BlockPos(4,5,12)));
        for(int x=1;x<=28;x++)for(int z=1;z<=22;z++){
            test.setBlock(x,4,z,STONE);
            if(x==1||x==28||z==1||z==22)for(int y=5;y<=12;y++)test.setBlock(x,y,z,STONE);
        }
        level.getDataStorage().set(PursuerSpatialStore.KEY,new PursuerSpatialStore());
    }
    private void spawn(boolean acoustic){
        if(mob!=null)mob.discard();
        mob=EncounterEntities.LISTENER.create(level);
        mob.moveTo(start.x,start.y,start.z,-90,0);
        mob.getRandom().setSeed(31415);
        mob.setPersistenceRequired();
        if(acoustic)mob.beginSilenceIntro();
        if(!level.noCollision(mob)||!level.addFreshEntity(mob)||!ManifestationController.owns(mob))test.fail("Spawn failed");
    }
    private EvidenceProbe probe(){return (EvidenceProbe)(Object)mob;}
    private Vec3 evidence(){
        var sample=probe().evidence().current(mob.tickCount);
        return sample==null?null:sample.position();
    }
    private void check(boolean success,String reason){
        if(!success)test.fail(reason+" at "+test.getTick()+" "+mob.diagnostics());
    }
    private void wall(int x,Block block){
        for(int y=5;y<=10;y++)for(int z=2;z<=21;z++)test.setBlock(x,y,z,block);
    }

    @GameTest(template="wty-lab:arena",batch="hearing",timeoutTicks=500,skyAccess=true)
    public void hearing(GameTestHelper helper){
        arena(helper);
        helper.onEachTick(()->{
            long t=test.getTick();
            if(t==10){
                spawn(false);
                mob.hear(start.add(50.01,0,0),null);
                check(evidence()==null,"Normal hearing exceeded 50");
                mob.hear(start.add(50,0,0),null);
                check(start.add(50,0,0).equals(evidence()),"Normal hearing fell short of 50");
                spawn(false);
                check(evidence()==null,"New body inherited an old target");
                mob.hear(start.add(1,0,0),null);
            }
            if(t>10&&t<=80&&t%3==0&&mob.uprightStage()==0&&!stood){
                mob.hear(start.add(1,0,.1),null);
                int sweep=probe().searchStarted();
                if(sweep>=0&&firstSweep<0)firstSweep=sweep;
                if(firstSweep>=0)check(sweep==firstSweep,"Restarted sweep on near-identical sound");
            }
            if(t>10&&t<180&&!stood&&mob.uprightStage()==2){
                check(firstSweep>=0&&mob.hearingMultiplier()==2,"No sensory stand");
                Vec3 far=mob.position().add(100,0,0);
                mob.hear(far.add(.01,0,0),null);
                check(!far.add(.01,0,0).equals(evidence()),"Upright hearing exceeded 100");
                mob.hear(far,null);
                check(far.equals(evidence()),"Upright hearing stopped at patrol boundary");
                stood=true;
            }
            if(t==190){
                check(stood&&mob.hearingMultiplier()==1,"Stand did not finish");
                spawn(true);
                mob.hearAcoustic(start,null,100);
            }
            if(t==268){
                check(!mob.silenceIntro()&&evidence()==null,"Intro admitted a sample");
                mob.hearAcoustic(mob.position(),mob,100);
            }
            if(t==280){
                check(evidence()==null,"Self noise");
                sound=start.add(10,0,0);
                mob.hearAcoustic(sound,null,90);
            }
            if(t==288)check(sound.equals(evidence())&&!mob.visualConfirmed(),"Missing acoustic evidence");
            if(t==415){
                check(evidence()==null&&!mob.visualConfirmed(),"Stale acoustic pursuit");
                mob.discard();test.succeed();
            }
        });
    }

    @GameTest(template="wty-lab:arena",batch="change",timeoutTicks=450,skyAccess=true)
    public void terrainChange(GameTestHelper helper){
        arena(helper);
        helper.onEachTick(()->{
            long t=test.getTick();
            if(t==10){
                spawn(false);
                sound=start.add(22,0,0);
                mob.hear(sound,null);
            }
            if(t==58)wall(10,STONE);
            if(t>58&&t<102)check(mob.getBoundingBox().maxX<=start.x+6.00001,"Crossed wall");
            if(t==102)wall(10,AIR);
            if(t>102&&mob.position().distanceTo(sound)<2.8){
                check(mob.onGround(),"Arrived off ground");
                verifyStorage();
                var learned=PursuerSpatialStore.get(level).memory.transitions();
                spawn(false);
                check(evidence()==null&&PursuerSpatialStore.get(level).memory.transitions().equals(learned),
                        "New body lost map or inherited target");
                mob.discard();test.succeed();
            }
            if(t==390)test.fail("Did not recover after opening");
        });
    }

    @GameTest(template="wty-lab:arena",batch="boat",timeoutTicks=390,skyAccess=true)
    public void solidEntity(GameTestHelper helper){
        arena(helper);
        var boat=new net.minecraft.world.entity.vehicle.Boat(level,start.x+9,start.y,start.z);
        helper.onEachTick(()->{
            long t=test.getTick();
            if(t==10){
                spawn(false);
                sound=start.add(22,0,0);
                mob.hear(sound,null);
            }
            if(t==35)check(level.addFreshEntity(boat),"Boat spawn");
            if(t<=35)return;
            if(Math.abs(mob.getX()-boat.getX())<.5&&Math.abs(mob.getZ()-boat.getZ())>1.6)reached=true;
            if(mob.position().distanceTo(sound)<2.8){
                check(reached&&boat.position().distanceTo(start.add(9,0,0))<1,"Pushed the obstacle instead of detouring");
                check(PursuerSpatialStore.get(level).memory.transitions().stream().noneMatch(e->e.failures()>0),
                        "Learned dynamic obstruction as terrain");
                boat.discard();mob.discard();test.succeed();
            }
            if(t==360)check(false,"Solid entity stalled approach");
        });
    }

    @AfterBatch(batch="boat")
    public void cleanupBoat(ServerLevel world){ManifestationController.stop();}

    @GameTest(template="wty-lab:arena",batch="clearance",timeoutTicks=60,skyAccess=true)
    public void clearance(GameTestHelper helper){
        arena(helper);
        helper.runAtTickTime(10,()->{
            spawn(false);
            // The last toe on x=9 supports the full body until its center passes x=10.
            for(int y=5;y<=8;y++)for(int z=11;z<=12;z++)test.setBlock(9,y,z,STONE);
            Vec3 landing=start.add(7,0,0),lip=start.add(6,4,0);
            check(PursuerTerrain.supported(mob,lip)&&PursuerTerrain.supported(mob,landing),"Missing support");
            check(!PursuerTerrain.passage(mob,lip,landing),"Accepted four-block drop");
            for(int z=11;z<=12;z++)test.setBlock(9,8,z,AIR);
            lip=lip.add(0,-1,0);
            check(PursuerTerrain.passage(mob,lip,landing),"Rejected clear three-block drop");
            test.setBlock(11,10,12,STONE);
            check(PursuerTerrain.clear(mob,landing)&&!PursuerTerrain.passage(mob,lip,landing),
                    "Ignored obstruction above otherwise clear landing");

            wall(17,STONE);
            Vec3 doorway=start.add(13,0,0);
            for(int y=5;y<=9;y++)test.setBlock(17,y,11,AIR);
            check(!PursuerTerrain.clear(mob,doorway),"Accepted one-wide door");
            for(int y=5;y<=8;y++)test.setBlock(17,y,12,AIR);
            check(!PursuerTerrain.clear(mob,doorway),"Accepted four-high corner");
            test.setBlock(17,9,12,AIR);
            check(PursuerTerrain.clear(mob,doorway)&&level.noCollision(mob,
                    mob.getBoundingBox().move(doorway.subtract(start))),"Rejected clear 2x5 door");
            mob.discard();test.succeed();
        });
    }

    private void verifyStorage(){
        var original=PursuerSpatialStore.get(level).memory;
        check(original.edgeCount()>4,"No confirmed passages");
        level.getDataStorage().save();
        var server=level.getServer();
        var directory=server.getWorldPath(LevelResource.ROOT).resolve("data").toFile();
        var cold=new DimensionDataStorage(directory,server.getFixerUpper(),level.registryAccess());
        var restored=PursuerSpatialStore.get(cold).memory;
        check(restored!=original&&restored.visits().equals(original.visits())
                &&restored.transitions().equals(original.transitions()),"SavedData disk round-trip changed memory");
    }

    @GameTest(template="wty-lab:arena",batch="soak",timeoutTicks=40000,skyAccess=true)
    public void patrol(GameTestHelper helper){
        arena(helper);
        int ticks=Integer.getInteger("lab.soak",2400);
        if(ticks<400||ticks>39000)test.fail("labSoak must be 400..39000");
        for(int x=8;x<=24;x+=5)for(int z=5;z<21;z+=5)
            for(int y=5;y<=10;y++)test.setBlock(x,y,z,OAK_LOG);
        helper.onEachTick(()->{
            long t=test.getTick();
            if(t<10)return;
            if(t==10){
                spawn(false);previous=mob.position();
                PursuerLab.nanos.clear();
                return;
            }
            if(t%500==0)test.setNight();
            check(mob.isAlive()&&evidence()==null,"Lost patrol or invented evidence");
            double step=mob.position().distanceTo(previous);
            walked+=step;
            previous=mob.position();
            still=step<.01?still+1:0;
            maxStill=Math.max(maxStill,still);
            if(t==10+ticks){
                var times=PursuerLab.nanos;
                times.sort(Long::compare);
                var memory=PursuerSpatialStore.get(level).memory;
                System.out.printf(Locale.ROOT,"WTY_SOAK ticks=%d distance=%.2f maxStill=%d visits=%d edges=%d meanUs=%.1f p95Us=%.1f p99Us=%.1f over50ms=%d serverLast100Ms=%.2f heapMiB=%d%n",
                        times.size(),walked,maxStill,memory.visitCount(),memory.edgeCount(),
                        times.stream().mapToLong(Long::longValue).average().orElseThrow()/1000,
                        times.get(times.size()*95/100)/1000.,times.get(times.size()*99/100)/1000.,
                        times.stream().filter(n->n>50000000).count(),level.getServer().getAverageTickTimeNanos()/1e6,
                        (Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())>>20);
                check(walked>ticks*.04&&maxStill<60,"Patrol stalled");
                verifyStorage();
                mob.discard();test.succeed();
            }
        });
    }

    private static ServerPlayer actor;
    private static EmbeddedChannel channel;
    @AfterBatch(batch="vision")
    public void closeActor(ServerLevel world){
        if(actor!=null)world.getServer().getPlayerList().remove(actor);
        if(channel!=null)channel.finishAndReleaseAll();
        actor=null;channel=null;
        ManifestationController.stop();
    }
    @GameTest(template="wty-lab:arena",batch="vision",timeoutTicks=260,skyAccess=true)
    public void visionAndContact(GameTestHelper helper){
        arena(helper);
        // A real ServerPlayer with the GameTest network connection. Only the
        // fixture player is placed between observations, never the creature.
        helper.onEachTick(()->{
            long t=test.getTick();
            if(t==12){
                // The vanilla mock permanently returns isCreative()==true in 1.21.1.
                var cookie=CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(),"lab-survival"),false);
                var connection=new Connection(PacketFlow.SERVERBOUND);
                channel=new EmbeddedChannel(connection);
                actor=new ServerPlayer(level.getServer(),level,cookie.gameProfile(),cookie.clientInformation());
                level.getServer().getPlayerList().placeNewPlayer(connection,actor,cookie);
                actor.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                actor.moveTo(start.x+18,start.y,start.z,90,0);
                actor.setNoGravity(true);
                spawn(false);
            }
            if(t==22){
                check(mob.visualConfirmed()&&mob.uprightStage()==0&&mob.runningAnimation(),"Visual pursuit did not start directly");
                previous=evidence();
                wall(12,STONE);
                actor.moveTo(start.x+17,start.y,start.z+5,90,0);
            }
            if(t==27){
                check(!mob.visualConfirmed()&&previous.equals(evidence()),"Tracked hidden player");
                check(probe().evidence().continuingPursuit(mob.tickCount),"Occlusion prematurely ended chase gait commitment");
                wall(12,AIR);
                actor.moveTo(mob.getX()+4,mob.getY(),mob.getZ(),90,0);
            }
            if(t==43){
                check(mob.visualConfirmed()&&mob.attackPoseTicks()>0,"Missing visible contact");
                health=actor.getHealth();
                actor.moveTo(start.x+20,start.y,start.z,90,0);
            }
            if(t==65){
                check(actor.getHealth()==health,"Resolved a stale contact");
                mob.discard();
                actor.moveTo(start.x+12,start.y,start.z,90,0);
                spawn(false);
                mob.beginNightPatrol(actor);
                mob.hear(actor.position(),actor);
            }
            if(t==78){
                check(mob.stalking()&&!mob.visualConfirmed()&&evidence()==null,"Night patrol engaged a player");
                test.setDayTime(1000);
            }
            if(t==82){
                check(!mob.isAlive(),"Daylight did not end night patrol");
                test.setNight();
                wall(28,AIR);
                spawn(false);
                var sensors=new PursuerSensors(mob);
                actor.moveTo(start.x+25.01,start.y,start.z,90,0);
                check(!sensors.track(actor,p->true),"Sight exceeded 25");
                actor.moveTo(start.x+25,start.y,start.z,90,0);
                check(sensors.track(actor,p->true),"Sight fell short of 25");
                actor.setShiftKeyDown(true);
                level.gameEvent(GameEvent.STEP,actor.position(),GameEvent.Context.of(actor));
                check(evidence()==null,"Heard a sneaking step");
                actor.setShiftKeyDown(false);
                level.gameEvent(GameEvent.STEP,actor.position(),GameEvent.Context.of(actor));
                check(actor.position().equals(evidence()),"Lost ordinary step dispatch");
                mob.discard();
                test.succeed();
            }
        });
    }

    @GameTest(template="wty-lab:arena",batch="illumination",timeoutTicks=200,skyAccess=true)
    public void illumination(GameTestHelper helper){
        arena(helper);
        var cache=new FunctionalDynamicLight.ItemSamples();
        var drop=new ItemEntity(level,start.x+3,start.y,start.z,new ItemStack(Items.LANTERN));
        level.addFreshEntity(drop);
        helper.runAtTickTime(10,()->{
            var pos=drop.blockPosition();
            for(int dx=-1;dx<20;dx++){
                var q=pos.offset(dx,0,0);
                helper.assertTrue(FunctionalDynamicLight.blockLight(level,q,cache)==
                        FunctionalDynamicLight.blockLight(level,q),"Item light mismatch");
            }
            helper.assertTrue(FunctionalDynamicLight.blockLight(level,pos,cache)==12,"Missing dropped light");
            BlackoutLighting.set(level.getLightEngine(),new BlackoutRegion(pos.getX(),pos.getY(),pos.getZ(),12,6));
            try{
                helper.assertTrue(FunctionalDynamicLight.blockLight(level,pos,cache)==0,"BLACKOUT leaked light");
            }finally{
                BlackoutLighting.set(level.getLightEngine(),null);
            }
            drop.discard();
            helper.assertTrue(FunctionalDynamicLight.blockLight(level,pos,cache)==0,"Stale discarded source");
            helper.setBlock(4,4,12,SEA_LANTERN);
        });
        helper.runAtTickTime(50,()->spawn(false));
        helper.runAtTickTime(59,()->{
            check(mob.repelling()&&mob.getNavigation().isDone(),"Exposed body kept moving");
            mob.hear(start.add(3,0,0),null);
            check(evidence()==null,"Repulsion accepted new hunt");
        });
        helper.runAtTickTime(150,()->{
            check(!mob.isAlive(),"Unfinished repulsion");
            test.succeed();
        });
    }
}
