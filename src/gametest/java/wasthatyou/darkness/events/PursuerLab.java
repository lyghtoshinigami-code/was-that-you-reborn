package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.Blocks.*;

/** One active manifestation per server. Run sequentially with normal entity ticks and collisions. */
public final class PursuerLab implements FabricGameTest {
    public static final List<Long> nanos = new ArrayList<>();
    public static long started;
    public static int nativePlans, localCalls, lightSamples, bodyChecks, blockQueries;
    public static boolean ticking;
    private static final int LIMIT = 380;
    private enum Scene { PLAIN, JUNGLE, FOREST, VERTICAL, CAVERN, PLATFORM, MAZE, DETOUR, LIGHT, CROWD }
    private record Trial(Scene scene, int seed) {}
    private final List<Trial> trials = new ArrayList<>();
    private final List<Cow> herd = new ArrayList<>();
    private final List<Trial> failed = new ArrayList<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private GameTestHelper test;
    private ServerLevel level;
    private ListeningEntity mob;
    private Vec3 target, previous;
    private BlockPos origin, lastCell;
    private int trial, age, idle, streak, worst, stalls, recovered, recoveryTicks, returns;
    private double distance;

    @GameTest(template="wty-lab:arena", timeoutTicks=60000, skyAccess=true)
    public void navigation(GameTestHelper helper) {
        test = helper;
        level = helper.getLevel();
        origin = helper.absolutePos(new BlockPos(0, 0, 0));
        String filter = System.getProperty("lab.scenes", "");
        for (String seed : System.getProperty("lab.seeds", "17,83").split(",")) {
            for (Scene scene : Scene.values()) {
                if (filter.isBlank() || Arrays.asList(filter.split(",")).contains(scene.name()))
                    trials.add(new Trial(scene, Integer.parseInt(seed)));
            }
        }
        if (trials.isEmpty() || trials.size() > 140) helper.fail("Select 1..140 trials");
        prepare();
        helper.onEachTick(this::sample);
    }

    private void box(int x, int y, int z, int maxX, int maxY, int maxZ, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(x,y,z), origin.offset(maxX,maxY,maxZ))) {
            level.setBlock(p, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private void wall(int x, int gap, int width) {
        box(x,5,2,x,11,gap-1,STONE);
        box(x,5,gap+width,x,11,21,STONE);
    }

    private void prepare() {
        Trial row = trials.get(trial);
        Random random = new Random(row.seed());
        test.setNight();
        // Independent cold runs in a disposable GameTest world.
        level.getDataStorage().set("wty_pursuer_spatial", new PursuerSpatialStore());
        box(1,5,1,28,14,22,AIR);
        box(1,4,1,28,4,22,STONE);
        box(1,5,1,28,12,1,STONE);
        box(1,5,22,28,12,22,STONE);
        box(1,5,2,1,12,21,STONE);
        box(28,5,2,28,12,21,STONE);
        int startY = 5;
        switch (row.scene()) {
            case PLAIN -> {}
            case JUNGLE -> {
                for (int x=6; x<24; x++) for (int z=2; z<=21; z++) {
                    // Alternating lanes, dense canopy and side obstacles. Preserve a continuous 2x5 route.
                    int center = x<10 || x>19 ? 12 : 16;
                    if (Math.abs(x-10)<=1 || Math.abs(x-19)<=1) {
                        if (z>=11 && z<=16) continue;
                    }
                    if (z==center || z==center-1) continue;
                    if (random.nextDouble()<.55) box(x,5,z,x,10,z,JUNGLE_LOG);
                    else if (random.nextBoolean()) box(x,5,z,x,5,z,FERN);
                }
                for (int x=6; x<24; x++) for (int z=2; z<=21; z++)
                    level.setBlock(origin.offset(x,10,z), JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true), 2);
                box(7,5,10,7,9,10,JUNGLE_LOG);
                level.setBlock(origin.offset(7,6,11), VINE.defaultBlockState().setValue(VineBlock.NORTH,true), 2);
            }
            case FOREST -> {
                for (int x=6; x<=23; x++) for (int z=2; z<=21; z++) {
                    if (Math.abs(z-12)>2 && random.nextInt(5)==0) box(x,5,z,x,11,z,OAK_LOG);
                    else if (random.nextInt(6)==0) box(x,5,z,x,5,z,STONE_SLAB);
                }
                box(10,5,2,13,5,21,DIRT);
                box(16,5,2,17,5,21,STONE_SLAB);
            }
            case VERTICAL -> {
                box(2,13,2,27,13,21,STONE);
                box(2,5,2,9,7,21,STONE);
                box(10,5,2,12,6,21,STONE);
                box(13,5,2,15,5,21,STONE);
                for (int z=2; z<=21; z++)
                    level.setBlock(origin.offset(16,5,z), STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.WEST), 2);
                startY=8;
            }
            case CAVERN -> {
                box(2,10,2,27,10,21,STONE);
                wall(8,8,2); wall(14,14,2); wall(20,9,2);
            }
            case PLATFORM -> {
                box(2,5,2,12,7,21,STONE);
                startY=8;
            }
            case MAZE -> {
                wall(8,15,3); wall(15,7,2); wall(21,13,3);
                box(8,5,11,8,10,11,AIR); // false one-wide opening
                box(15,5,11,15,8,13,AIR); // false four-high opening
            }
            case DETOUR -> {
                box(7,5,6,15,11,6,STONE);
                box(7,5,17,15,11,17,STONE);
                box(15,5,6,15,11,17,STONE);
            }
            case LIGHT -> box(13,5,11,13,5,12,SEA_LANTERN);
            case CROWD -> {
                for (int x=9; x<=21; x+=4) {
                    Cow cow = EntityType.COW.create(level);
                    cow.moveTo(origin.getX()+x,origin.getY()+5,origin.getZ()+10+random.nextInt(4),0,0);
                    cow.getRandom().setSeed(row.seed()+x);
                    level.addFreshEntity(cow);
                    herd.add(cow);
                }
            }
        }
        double shift = Math.floorMod(row.seed(), 4)==1 ? 0 : .45;
        previous = Vec3.atLowerCornerOf(origin).add(row.scene()==Scene.DETOUR?11:4, startY, 12+shift);
        target = Vec3.atLowerCornerOf(origin).add(26,5,12);
        idle=streak=worst=stalls=recovered=recoveryTicks=returns=0;
        visited.clear();
        lastCell=null;
        distance=0;
        age=-12; // settle light updates before spawning
    }

    private boolean reached(Vec3 at) {
        return mob.onGround() && Math.abs(at.y-target.y)<=1.6 && at.subtract(target).horizontalDistance()<=2.8
            && level.clip(new ClipContext(at.add(0,1.4,0),target.add(0,.5,0),ClipContext.Block.COLLIDER,
                   ClipContext.Fluid.NONE,mob)).getType()==HitResult.Type.MISS;
    }

    private void sample() {
        if (trial>=trials.size() || ++age<0) return;
        Trial row=trials.get(trial);
        if (age==0) {
            mob=EncounterEntities.LISTENER.create(level);
            mob.moveTo(previous.x,previous.y,previous.z,-90,0);
            mob.getRandom().setSeed(row.seed());
            mob.setPersistenceRequired();
            if (!mob.v10Model() || mob.getBbWidth()!=PursuerNavigationSize.WIDTH
                    || mob.getBbHeight()!=PursuerNavigationSize.HEIGHT || !level.noCollision(mob)
                    || !level.addFreshEntity(mob) || !ManifestationController.owns(mob)) test.fail("Invalid V10 spawn "+row);
            nanos.clear();
            nativePlans=localCalls=bodyChecks=lightSamples=blockQueries=0;
            mob.hear(target,null); // exactly one sample, never refresh an expired objective
            return;
        }
        if (age%20==1) for (Cow cow : herd) {
            cow.getNavigation().moveTo(cow.getX(),cow.getY(),origin.getZ()+(cow.getZ()<origin.getZ()+12?17:7),1);
        }
        Vec3 at=mob.position();
        double moved=at.distanceTo(previous);
        distance+=moved;
        previous=at;
        BlockPos cell=BlockPos.containing(at);
        if (!cell.equals(lastCell) && !visited.add(cell)) returns++;
        lastCell=cell;
        if (moved<.01 && !mob.targeting() && mob.uprightStage()==0 && mob.attackPoseTicks()==0
                && !mob.lightRoaring() && !mob.repelling()) {
            idle++;
            worst=Math.max(worst,++streak);
            if (streak==30) stalls++;
        } else {
            if (streak>=30 && moved>=.01) { recovered++; recoveryTicks+=streak; }
            streak=0;
        }
        boolean success=mob.isAlive() && reached(at);
        if (!success && age<LIMIT && mob.isAlive()) return;
        if (nanos.isEmpty()) test.fail("Missing entity ticks "+row);
        nanos.sort(Long::compare);
        if (!success) failed.add(row);
        System.out.printf(Locale.ROOT,
            "WTY_LAB,%s,%d,%b,%d,%d,%d,%d,%d,%d,%d,%.2f,%d,%d,%d,%d,%.1f,%.1f,%d,%d%n",
            row.scene(),row.seed(),success,age,idle,worst,stalls,recovered,recoveryTicks,returns,distance,
            nativePlans,localCalls,bodyChecks,lightSamples,nanos.stream().mapToLong(Long::longValue).average().orElseThrow()/1000,
            nanos.get((nanos.size()-1)*95/100)/1000.0,nanos.size(),blockQueries);
        if (!success) System.out.println("WTY_FAILURE "+row+" "+at.subtract(Vec3.atLowerCornerOf(origin))+" "+mob.diagnostics());
        mob.discard();
        herd.forEach(Cow::discard);
        herd.clear();
        if (++trial<trials.size()) prepare();
        else if (!failed.isEmpty()) test.fail("Incomplete routes: "+failed);
        else test.succeed();
    }
}
