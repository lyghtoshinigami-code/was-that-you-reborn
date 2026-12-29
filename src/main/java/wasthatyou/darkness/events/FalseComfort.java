package wasthatyou.darkness.events;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.OmnipresenceSoundscape.Cue;
import static wasthatyou.darkness.events.FalseComfortRules.*;

/** Temporary, owner-only visual anomalies. No world block, light, collision or inventory is changed on the server. */
final class FalseComfort {
    private FalseComfort(){}
    private record Image(BlockPos pos,BlockState real,BlockState apparent){}
    private record Scene(ServerPlayer owner,ServerLevel level,List<Image> images,long expires){}
    private static Scene scene;
    static boolean active(){return scene!=null;}
    static void clear(){scene=null;}
    private static boolean eligible(ServerPlayer p){
        return p.isAlive()&&!p.isSleeping()&&!p.isSpectator()&&!p.isCreative()&&!p.hasDisconnected()
            &&p.serverLevel().dimension().equals(Level.OVERWORLD);
    }
    private static boolean loaded(ServerLevel l,BlockPos pos){
        return pos.getY()>=l.getMinBuildHeight()&&pos.getY()<l.getMaxBuildHeight()
            &&l.hasChunkAt(pos)&&l.getWorldBorder().isWithinBounds(pos);
    }
    private static boolean hidden(ServerPlayer p,BlockPos at){
        Vec3 delta=Vec3.atCenterOf(at).subtract(p.getEyePosition());
        return visibleRange(p.distanceToSqr(Vec3.atCenterOf(at)))&&delta.lengthSqr()>1
            &&delta.normalize().dot(p.getLookAngle())<-.10;
    }
    private static void send(ServerPlayer p,BlockPos at,BlockState state){
        p.connection.send(new ClientboundBlockUpdatePacket(at,state));
    }
    static void cancel(ServerPlayer p){if(scene!=null&&scene.owner()==p)restore();}
    static void restore(){
        Scene s=scene;scene=null;if(s==null)return;
        ServerPlayer p=s.owner();
        if(p.hasDisconnected()||p.serverLevel()!=s.level())return; // Dimension/chunk reload refreshes the real state.
        for(Image i:s.images())if(loaded(s.level(),i.pos()))send(p,i.pos(),s.level().getBlockState(i.pos()));
    }
    static void retain(MinecraftServer server){
        Scene s=scene;if(s==null)return;
        ServerPlayer p=s.owner();
        if(server.getPlayerList().getPlayer(p.getUUID())!=p||!eligible(p)||p.serverLevel()!=s.level()
                ||!DreadDirector.voicePhysicalFree()||s.level().getGameTime()>=s.expires()){
            restore();return;
        }
        for(Image i:s.images()){
            double distance=p.distanceToSqr(Vec3.atCenterOf(i.pos()));
            if(!loaded(s.level(),i.pos())||s.level().getBlockState(i.pos())!=i.real()
                    ||distance<=RESTORE_RANGE*RESTORE_RANGE||distance>24*24){
                restore();return;
            }
        }
    }
    record Outcome(Anomaly kind,Cue cue){}
    static Outcome test(ServerPlayer p,Anomaly kind,Cue last,Cue earlier){
        if(!eligible(p)||!DreadDirector.slotFree())return null;
        return play(p,kind,last,earlier);
    }
    static Outcome automatic(ServerPlayer p,Anomaly last,Cue lastCue,Cue earlier){
        if(!eligible(p)||!SafeHaven.near(p)||!DreadDirector.slotFree())return null;
        var candidates=new java.util.ArrayList<>(anomalies(last,p.serverLevel().random::nextInt));
        while(!candidates.isEmpty()){
            Anomaly k=candidates.remove(DreadRefinementRules.weightedIndex(candidates,a->DreadDirector.detailWeight(p.serverLevel(),"familiar:"+a.name(),12),p.serverLevel().random::nextInt));
            Outcome outcome=play(p,k,lastCue,earlier);if(outcome!=null)return outcome;
        }
        return null;
    }
    private static Outcome play(ServerPlayer p,Anomaly kind,Cue last,Cue earlier){
        ServerLevel l=p.serverLevel();
        if(kind==Anomaly.FOOTSTEP){Cue cue=Omnipresence.playFalseCue(p,true,last,earlier);return cue==null?null:new Outcome(kind,cue);}
        BlockPos center=p.blockPosition();
        // Scan at most 33*33*7 cells once per rare opportunity, no per-tick terrain search.
        // A random horizontal starting offset avoids selecting the same candidate deterministically.
        int sx=l.random.nextInt(33),sz=l.random.nextInt(33);
        for(int a=0;a<33;a++)for(int b=0;b<33;b++){
            int dx=(a+sx)%33-16,dz=(b+sz)%33-16;
            if(dx*dx+dz*dz<64||dx*dx+dz*dz>256)continue;
            for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                BlockPos q=center.offset(dx,dy,dz);
                if(!loaded(l,q)||!hidden(p,q))continue;
                List<Image> images=images(l,p,q,kind);
                if(images.isEmpty())continue;
                for(Image i:images)send(p,i.pos(),i.apparent());
                scene=new Scene(p,l,images,l.getGameTime()+illusionDuration(l.random::nextInt));
                return new Outcome(kind,null);
            }
        }
        return null;
    }
    /** A closing-door near miss changes only the recipient's distant visual state. */
    static boolean nearClose(ServerPlayer p,BlockPos q){
        if(!eligible(p)||!DreadDirector.slotFree())return false;
        ServerLevel l=p.serverLevel();BlockPos upper=q.above();
        if(!loaded(l,q)||!loaded(l,upper)||!hidden(p,q)||!hidden(p,upper))return false;
        BlockState lower=l.getBlockState(q),top=l.getBlockState(upper);
        if(!lower.is(BlockTags.WOODEN_DOORS)||!lower.hasProperty(DoorBlock.HALF)
                ||lower.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER||!lower.getValue(DoorBlock.OPEN)
                ||lower.getValue(DoorBlock.POWERED)||!top.is(lower.getBlock())||!top.getValue(DoorBlock.OPEN)
                ||top.getValue(DoorBlock.HALF)!=DoubleBlockHalf.UPPER||top.getValue(DoorBlock.POWERED)
                ||l.hasNeighborSignal(q)||l.hasNeighborSignal(upper))return false;
        List<Image> images=List.of(new Image(q,lower,lower.setValue(DoorBlock.OPEN,false)),new Image(upper,top,top.setValue(DoorBlock.OPEN,false)));
        for(Image image:images)send(p,image.pos(),image.apparent());
        scene=new Scene(p,l,images,l.getGameTime()+illusionDuration(l.random::nextInt));return true;
    }
    private static List<Image> images(ServerLevel l,ServerPlayer p,BlockPos q,Anomaly kind){
        BlockState state=l.getBlockState(q);
        if(kind==Anomaly.DOOR){
            BlockPos upper=q.above();
            if(!loaded(l,upper)||!hidden(p,upper)||!state.is(BlockTags.WOODEN_DOORS)
                    ||!state.hasProperty(DoorBlock.HALF)||state.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER
                    ||state.getValue(DoorBlock.OPEN)||state.getValue(DoorBlock.POWERED)
                    ||l.hasNeighborSignal(q)||l.hasNeighborSignal(upper))return List.of();
            BlockState top=l.getBlockState(upper);
            if(!top.is(state.getBlock())||top.getValue(DoorBlock.HALF)!=DoubleBlockHalf.UPPER
                    ||top.getValue(DoorBlock.OPEN)||top.getValue(DoorBlock.POWERED))return List.of();
            return List.of(new Image(q,state,state.setValue(DoorBlock.OPEN,true)),
                new Image(upper,top,top.setValue(DoorBlock.OPEN,true)));
        }
        if(kind==Anomaly.TORCH){
            if(!state.is(Blocks.TORCH)&&!state.is(Blocks.WALL_TORCH))return List.of();
            return List.of(new Image(q,state,Blocks.AIR.defaultBlockState()));
        }
        if(kind!=Anomaly.CAMPFIRE)return List.of();
        if(state.is(Blocks.CAMPFIRE)&&!state.getValue(BlockStateProperties.LIT)
                &&!state.getValue(BlockStateProperties.WATERLOGGED))
            return List.of(new Image(q,state,state.setValue(BlockStateProperties.LIT,true)));
        // A phantom new fire only on bare solid mineral ground, away from actors and real blocks.
        if(!state.isAir()||!loaded(l,q.below())||!loaded(l,q.above())||!l.getBlockState(q.above()).isAir()
                ||!l.getFluidState(q).isEmpty()||!l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new AABB(q).inflate(1)).isEmpty())
            return List.of();
        BlockState floor=l.getBlockState(q.below());
        if(!floor.is(Blocks.STONE)&&!floor.is(Blocks.COBBLESTONE)&&!floor.is(Blocks.DEEPSLATE)&&!floor.is(Blocks.STONE_BRICKS))
            return List.of();
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL){
            BlockPos side=q.relative(dir);if(!loaded(l,side)||!l.getBlockState(side).isAir())return List.of();
        }
        return List.of(new Image(q,state,Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT,true)));
    }
}
