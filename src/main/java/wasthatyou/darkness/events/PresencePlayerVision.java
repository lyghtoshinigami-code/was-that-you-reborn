package wasthatyou.darkness.events;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Bounded visual sampling of the loaded world; observations are not remote interaction targets. */
final class PresencePlayerVision {
    static final int CHUNKS=16, RANGE=CHUNKS*16, RAYS_PER_PASS=8, PERIOD=2;
    enum Kind { TIMBER, COAL, IRON, DIAMOND, ROCK }
    private record Seen(Kind kind,int tick){}
    private final LinkedHashMap<BlockPos,Seen> seen=new LinkedHashMap<>();
    private final Map<BlockPos,Integer> rejected=new HashMap<>();
    private static final float[] PITCH={0,-5,5,-12,12,-23,23,-38,38,-57,57,-75,75};
    private int cursor;
    private String dimension="";
    static double radiusSquared(){return (double)RANGE*RANGE;}

    // Traverse chunk boundaries before calling the vanilla ray tracer. Stop before
    // the first unloaded chunk, including both adjacent chunks at corner crossings.
    private static Vec3 loadedEnd(ServerLevel l,Vec3 eye,Vec3 delta){
        int x=((int)Math.floor(eye.x))>>4,z=((int)Math.floor(eye.z))>>4;
        int y=(int)Math.floor(eye.y);
        if(!l.hasChunkAt(new BlockPos(x*16,y,z*16)))return eye;
        int sx=delta.x>0?1:delta.x<0?-1:0,sz=delta.z>0?1:delta.z<0?-1:0;
        double tx=sx==0?Double.POSITIVE_INFINITY:((sx>0?(x+1)*16.0:x*16.0)-eye.x)/delta.x;
        double tz=sz==0?Double.POSITIVE_INFINITY:((sz>0?(z+1)*16.0:z*16.0)-eye.z)/delta.z;
        double dx=sx==0?Double.POSITIVE_INFINITY:16/Math.abs(delta.x);
        double dz=sz==0?Double.POSITIVE_INFINITY:16/Math.abs(delta.z);
        while(Math.min(tx,tz)<=1){
            double t=Math.min(tx,tz);
            boolean crossX=tx<=tz+1e-10,crossZ=tz<=tx+1e-10;
            if((crossX&&!l.hasChunkAt(new BlockPos((x+sx)*16,y,z*16)))||
               (crossZ&&!l.hasChunkAt(new BlockPos(x*16,y,(z+sz)*16)))||
               (crossX&&crossZ&&!l.hasChunkAt(new BlockPos((x+sx)*16,y,(z+sz)*16))))
                return eye.add(delta.scale(Math.max(0,t-.001)));
            if(crossX){x+=sx;tx+=dx;}
            if(crossZ){z+=sz;tz+=dz;}
        }
        return eye.add(delta);
    }
    private static Kind classify(net.minecraft.world.level.block.state.BlockState s){
        if(s.is(BlockTags.LOGS))return Kind.TIMBER;
        if(s.is(Blocks.COAL_ORE)||s.is(Blocks.DEEPSLATE_COAL_ORE))return Kind.COAL;
        if(s.is(Blocks.IRON_ORE)||s.is(Blocks.DEEPSLATE_IRON_ORE))return Kind.IRON;
        if(s.is(Blocks.DIAMOND_ORE)||s.is(Blocks.DEEPSLATE_DIAMOND_ORE))return Kind.DIAMOND;
        if(s.is(BlockTags.BASE_STONE_OVERWORLD))return Kind.ROCK;
        return null;
    }
    void tick(OtherPresenceEntity b,ServerLevel l,int age){
        String dim=l.dimension().location().toString();
        if(!dim.equals(dimension)){dimension=dim;seen.clear();rejected.clear();cursor=0;}
        if(age%PERIOD!=0)return;
        if(age%20==0){
            seen.entrySet().removeIf(e->age-e.getValue().tick()>1200||b.blockPosition().distSqr(e.getKey())>radiusSquared());
            rejected.entrySet().removeIf(e->e.getValue()<=age);
        }
        Vec3 eye=b.getEyePosition();
        for(int i=0;i<RAYS_PER_PASS;i++){
            int sample=cursor++&0x7fffffff;
            // One current-view sample; remaining samples simulate periodic looking around.
            float yaw=i==0?b.getYRot()+(sample%5-2)*12f:(float)((sample*137.50776405)%360);
            float pitch=i==0?b.getXRot():PITCH[(sample/3)%PITCH.length];
            double a=Math.toRadians(yaw),v=Math.toRadians(pitch);
            Vec3 delta=new Vec3(-Math.sin(a)*Math.cos(v),-Math.sin(v),Math.cos(a)*Math.cos(v)).scale(RANGE);
            Vec3 end=loadedEnd(l,eye,delta);
            if(end.distanceToSqr(eye)<1)continue;
            var hit=l.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,b));
            if(hit.getType()!=HitResult.Type.BLOCK)continue;
            var q=hit.getBlockPos();
            if(!l.hasChunkAt(q)||!b.perceptionLit(l,q))continue;
            Kind kind=classify(l.getBlockState(q));if(kind==null)continue;
            if(kind==Kind.ROCK&&hit.getDirection().getAxis()==net.minecraft.core.Direction.Axis.Y)continue;
            if(kind==Kind.TIMBER&&!b.perceptionNaturalWood(l,q))continue;
            seen.remove(q);seen.put(q.immutable(),new Seen(kind,age));
            // Rocks are lower-value context and cannot evict all resource observations.
            int cap=kind==Kind.ROCK?48:64;
            int count=0;for(var e:seen.values())if(e.kind()==kind)count++;
            if(count>cap){var it=seen.entrySet().iterator();while(it.hasNext())if(it.next().getValue().kind()==kind){it.remove();break;}}
        }
    }
    BlockPos nearest(OtherPresenceEntity b,ServerLevel l,Kind kind,int age){
        BlockPos best=null;double score=Double.MAX_VALUE;
        for(var e:seen.entrySet()){
            var q=e.getKey();var s=e.getValue();double d=b.blockPosition().distSqr(q);
            if(s.kind()!=kind||age-s.tick()>1200||d<=100||d>radiusSquared()||!l.hasChunkAt(q)||rejected.getOrDefault(q,0)>age)continue;
            // Only invalidate when near enough to observe again; do not inspect hidden distant changes.
            double value=d+(age-s.tick())*.1;
            if(value<score){score=value;best=q;}
        }
        return best;
    }
    void reject(BlockPos q,int age){if(q!=null){rejected.put(q.immutable(),age+600);if(rejected.size()>256)rejected.remove(rejected.keySet().iterator().next());}}
    String status(){return "range="+RANGE+" seen="+seen.size()+" rejected="+rejected.size();}
}
