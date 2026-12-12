package wasthatyou.darkness;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.ArrayDeque;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;

/** Only a successful, recent self-placement can qualify. No client assertions. */
public final class LightPlacement {
    private record Attempt(ServerLevel level,BlockPos source,BlockPos feet,BlockPos eyes,
                           int before,int oldEmission,long tick){}
    private static final Map<ServerPlayer,Attempt> inFlight=new IdentityHashMap<>(),pending=new IdentityHashMap<>();
    private static final Map<ServerPlayer,Attempt> physicalSources=new IdentityHashMap<>();
    private LightPlacement(){}
    private static int blockLight(ServerLevel l,BlockPos a,BlockPos b){
        return Math.max(l.getBrightness(LightLayer.BLOCK,a),l.getBrightness(LightLayer.BLOCK,b));
    }
    public static void begin(ServerPlayer p,BlockPos pos){
        inFlight.remove(p);
        int threshold=DarknessRuntime.placementThreshold(p);
        if(threshold<=0)return;
        var l=p.serverLevel();var feet=p.blockPosition().immutable();var eyes=BlockPos.containing(p.getEyePosition());
        if(!l.hasChunkAt(pos)||!l.hasChunkAt(feet)||!l.hasChunkAt(eyes))return;
        int before=blockLight(l,feet,eyes);

        inFlight.put(p,new Attempt(l,pos.immutable(),feet,eyes,before,l.getBlockState(pos).getLightEmission(),l.getGameTime()));
    }
    public static void finish(ServerPlayer p,boolean success){
        var a=inFlight.remove(p);
        if(a==null||!success)return;
        int threshold=DarknessRuntime.placementThreshold(p);
        if(threshold<=0||a.level()!=p.serverLevel())return;
        int emitted=a.level().getBlockState(a.source()).getLightEmission();
        if(emitted<=a.oldEmission())return;
        if(emitted>=threshold)physicalSources.put(p,a);
        int caveThreshold=DarknessRuntime.safeLightThreshold();
        if(emitted-Math.min(a.source().distManhattan(a.feet()),a.source().distManhattan(a.eyes()))<caveThreshold)return;
        pending.put(p,a);
    }
    static boolean qualifies(ServerPlayer p,int threshold,int block,int solar){
        var a=pending.get(p);
        if(a==null)return false;
        var l=p.serverLevel();
        if(a.level()!=l||l.getGameTime()-a.tick()>8||!p.blockPosition().equals(a.feet())
                ||!BlockPos.containing(p.getEyePosition()).equals(a.eyes())||!l.hasChunkAt(a.source())){
            pending.remove(p);return false;
        }
        int actual=blockLight(l,a.feet(),a.eyes());
        if(actual<threshold)return false; // wait for real placed-block propagation, not portable light
        if(solar>=threshold||actual<=a.before()){pending.remove(p);return false;}
        int emitted=l.getBlockState(a.source()).getLightEmission();
        if(emitted<=a.oldEmission()){pending.remove(p);return false;}
        if(!reaches(l,a.source(),a.feet(),a.eyes(),emitted,threshold))return false;
        pending.remove(p);
        return true;
    }
    /** A recent real placement must have a propagation path to the creature, not merely to the player. */
    public static void awardPhysicalRepel(ServerLevel level,BlockPos feet,BlockPos chest,int threshold){
        var it=physicalSources.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();var p=entry.getKey();var a=entry.getValue();
            if(a.level()!=level||p.serverLevel()!=level)continue;
            if(level.getGameTime()-a.tick()>40){it.remove();continue;}
            if(!p.isAlive()||p.isCreative()||p.isSpectator()||!level.hasChunkAt(a.source()))continue;
            int emitted=level.getBlockState(a.source()).getLightEmission();
            if(emitted>a.oldEmission()&&reaches(level,a.source(),feet,chest,emitted,threshold)){
                DarknessMilestones.award(p,"not_yet");it.remove();
            }
        }
    }
    public static boolean torchReaches(ServerLevel level,BlockPos feet,BlockPos chest,int threshold){
        // A level 10 torch can contribute at most three blocks away to light 8+.
        for(BlockPos sample:new BlockPos[]{feet,chest}){
            for(int x=-3;x<=3;x++)for(int y=-3;y<=3;y++)for(int z=-3;z<=3;z++){
                var q=sample.offset(x,y,z);
                if(!level.hasChunkAt(q))continue;
                var s=level.getBlockState(q);
                var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock());
                boolean torch=s.is(net.minecraft.world.level.block.Blocks.TORCH)||s.is(net.minecraft.world.level.block.Blocks.WALL_TORCH)
                    ||(id.getNamespace().equals("was-that-you")&&(id.getPath().startsWith("damp_torch_")||id.getPath().startsWith("damp_wall_torch_")));
                if(torch&&reaches(level,q,feet,chest,s.getLightEmission(),threshold))return true;
            }
        }
        return false;
    }
    private record Ray(BlockPos pos,int light){}
    // Bounded light-path check through loaded blocks. Require measured server light
    // at the reached sample as well as a plausible propagation path from the new source.
    private static boolean reaches(ServerLevel l,BlockPos source,BlockPos feet,BlockPos eyes,int emission,int threshold){
        if(emission<threshold)return false;
        var queue=new ArrayDeque<Ray>();var visited=new HashMap<BlockPos,Integer>();
        queue.add(new Ray(source,emission));visited.put(source,emission);
        while(!queue.isEmpty()){
            var r=queue.removeFirst();
            if((r.pos().equals(feet)||r.pos().equals(eyes))&&l.getBrightness(LightLayer.BLOCK,r.pos())>=threshold)return true;
            if(r.light()<=threshold)continue;
            for(Direction d:Direction.values()){
                var q=r.pos().relative(d);
                if(!l.hasChunkAt(q))continue;
                int next=r.light()-Math.max(1,l.getBlockState(q).getLightBlock(l,q));
                if(next<threshold||visited.getOrDefault(q,-1)>=next)continue;
                if(next-Math.min(q.distManhattan(feet),q.distManhattan(eyes))<threshold)continue;
                visited.put(q,next);queue.addLast(new Ray(q,next));
            }
        }
        return false;
    }
    static void retain(java.util.List<ServerPlayer> players){pending.keySet().retainAll(players);inFlight.keySet().retainAll(players);physicalSources.entrySet().removeIf(e->!players.contains(e.getKey())||e.getKey().serverLevel()!=e.getValue().level()||e.getValue().level().getGameTime()-e.getValue().tick()>40);}
    static void clear(ServerPlayer p){pending.remove(p);inFlight.remove(p);}
    static void clear(){pending.clear();inFlight.clear();physicalSources.clear();}
}
