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
        if(before>=threshold)return;
        inFlight.put(p,new Attempt(l,pos.immutable(),feet,eyes,before,l.getBlockState(pos).getLightEmission(),l.getGameTime()));
    }
    public static void finish(ServerPlayer p,boolean success){
        var a=inFlight.remove(p);
        if(a==null||!success)return;
        int threshold=DarknessRuntime.placementThreshold(p);
        if(threshold<=0||a.level()!=p.serverLevel())return;
        int emitted=a.level().getBlockState(a.source()).getLightEmission();
        if(emitted<=a.oldEmission()||emitted<threshold)return;
        if(emitted-Math.min(a.source().distManhattan(a.feet()),a.source().distManhattan(a.eyes()))<threshold)return;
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
        if(block<threshold)return false; // allow vanilla light propagation, but never extend fatal deadline
        pending.remove(p);
        if(solar>=threshold||block<=a.before())return false;
        int emitted=l.getBlockState(a.source()).getLightEmission();
        return emitted>a.oldEmission()&&reaches(l,a.source(),a.feet(),a.eyes(),emitted,threshold);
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
    static void retain(java.util.List<ServerPlayer> players){pending.keySet().retainAll(players);inFlight.keySet().retainAll(players);}
    static void clear(ServerPlayer p){pending.remove(p);inFlight.remove(p);}
    static void clear(){pending.clear();inFlight.clear();}
}
