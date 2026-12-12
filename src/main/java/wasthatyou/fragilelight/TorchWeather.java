package wasthatyou.fragilelight;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;

public final class TorchWeather {
    private record Exposure(int moisture){}
    private record Change(LevelChunk chunk,BlockPos pos,BlockState old,int next,int moisture){}
    private static final Map<ServerLevel,Map<LevelChunk,Map<BlockPos,Exposure>>> worlds=new IdentityHashMap<>();
    private TorchWeather(){}
    static void initialize(){
        ServerChunkEvents.CHUNK_LOAD.register(TorchWeather::load);
        ServerChunkEvents.CHUNK_UNLOAD.register((level,chunk)->{
            var m=worlds.get(level);if(m!=null)m.remove(chunk);
        });
        ServerTickEvents.END_WORLD_TICK.register(TorchWeather::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->worlds.clear());
    }
    private static void load(ServerLevel level,LevelChunk chunk){
        if(!level.dimension().equals(Level.OVERWORLD))return;
        var positions=new HashMap<BlockPos,Exposure>();
        var sections=chunk.getSections();
        int ox=chunk.getPos().getMinBlockX(),oz=chunk.getPos().getMinBlockZ();
        for(int i=0;i<sections.length;i++){
            var section=sections[i];
            if(!section.maybeHas(FragileBlocks::tracked))continue;
            int oy=level.getMinBuildHeight()+i*16;
            for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)
                if(FragileBlocks.tracked(section.getBlockState(x,y,z)))
                    positions.put(new BlockPos(ox+x,oy+y,oz+z),new Exposure(FragileRules.stageMoisture(FragileBlocks.stage(section.getBlockState(x,y,z)))));
        }
        worlds.computeIfAbsent(level,k->new IdentityHashMap<>()).put(chunk,positions);
        // Queue recalculation of existing torch emitters in loaded chunks.
        for(var pos:positions.keySet())level.getChunkSource().getLightEngine().checkBlock(pos);
    }
    public static void changed(LevelChunk chunk,BlockPos pos,BlockState old,BlockState now){
        if(!(chunk.getLevel() instanceof ServerLevel level)||old==null)return;
        if(!FragileBlocks.tracked(old)&&!FragileBlocks.tracked(now))return;
        if(!level.dimension().equals(Level.OVERWORLD))return;
        var map=worlds.computeIfAbsent(level,k->new IdentityHashMap<>());
        var positions=map.computeIfAbsent(chunk,k->new HashMap<>());
        if(FragileBlocks.tracked(now))positions.put(pos.immutable(),new Exposure(FragileRules.stageMoisture(FragileBlocks.stage(now))));
        else positions.remove(pos);
    }
    /** A roar extinguishes one real torch without breaking the block or dropping items. */
    public static boolean canExtinguish(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos))return false;
        int stage=FragileBlocks.stage(level.getBlockState(pos));
        return stage>=0&&stage<3;
    }
    public static boolean extinguish(ServerLevel level,BlockPos pos){
        if(!canExtinguish(level,pos))return false;
        var old=level.getBlockState(pos);
        if(!level.setBlock(pos,FragileBlocks.withStage(old,3),3))return false;
        level.getChunkSource().getLightEngine().checkBlock(pos);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,pos.getX()+0.5,pos.getY()+0.6,pos.getZ()+0.5,12,0.16,0.22,0.16,0.025);
        return true;
    }
    private static void tick(ServerLevel level){
        if(level.getGameTime()%20!=0)return;
        var chunks=worlds.get(level);if(chunks==null)return;
        var changes=new ArrayList<Change>();
        for(var chunkEntry:chunks.entrySet()){
            if(!level.shouldTickBlocksAt(chunkEntry.getKey().getPos().toLong()))continue;
            var iter=chunkEntry.getValue().entrySet().iterator();
            while(iter.hasNext()){
                var e=iter.next();BlockPos pos=e.getKey();
                BlockState s=chunkEntry.getKey().getBlockState(pos);
                int stage=FragileBlocks.stage(s);
                if(stage<0){iter.remove();continue;}
                boolean rain=level.isRainingAt(pos)||level.isRainingAt(pos.above())&&level.canSeeSky(pos);
                int old=e.getValue().moisture();
                boolean heat=!rain&&old>0&&CoalMoisture.nearHeat(level,pos);
                int moisture=FragileRules.moistureProgress(old,rain,heat);
                int next=FragileRules.torchStage(stage,moisture);
                e.setValue(new Exposure(moisture));
                if(next!=stage)changes.add(new Change(chunkEntry.getKey(),pos,s,next,moisture));
            }
        }
        // Apply after iteration because the chunk hook also updates this index.
        for(var change:changes){
            if(!level.hasChunkAt(change.pos())||!level.getBlockState(change.pos()).equals(change.old()))continue;
            if(level.setBlock(change.pos(),FragileBlocks.withStage(change.old(),change.next()),3)){
                var positions=chunks.get(change.chunk());
                if(positions!=null)positions.put(change.pos().immutable(),new Exposure(change.moisture()));
                level.getChunkSource().getLightEngine().checkBlock(change.pos());
                if(change.next()==3)RebornAdvancements.witness(level,change.pos(),"under_the_weather");
            }
        }
    }
}
