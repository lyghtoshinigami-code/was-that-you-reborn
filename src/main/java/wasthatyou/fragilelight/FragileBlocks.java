package wasthatyou.fragilelight;

import net.minecraft.core.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

final class FragileBlocks {
    private static final Block[] FLOOR=new Block[4], WALL=new Block[4];
    private FragileBlocks(){}
    static void register(){
        FLOOR[0]=Blocks.TORCH; WALL[0]=Blocks.WALL_TORCH;
        for(int i=1;i<=3;i++){
            final int stage=i;
            FLOOR[i]=Registry.register(BuiltInRegistries.BLOCK,id("damp_torch_"+i),
                new Floor(BlockBehaviour.Properties.ofFullCopy(Blocks.TORCH)
                    .lightLevel(s->FragileRules.light(stage)).dropsLike(Blocks.TORCH)));
            WALL[i]=Registry.register(BuiltInRegistries.BLOCK,id("damp_wall_torch_"+i),
                new Wall(BlockBehaviour.Properties.ofFullCopy(Blocks.WALL_TORCH)
                    .lightLevel(s->FragileRules.light(stage)).dropsLike(Blocks.TORCH)));
        }
    }
    static ResourceLocation id(String key){return ResourceLocation.fromNamespaceAndPath("was-that-you",key);}
    static int stage(BlockState s){
        for(int i=0;i<4;i++)if(s.getBlock()==FLOOR[i] || s.getBlock()==WALL[i])return i;
        return -1;
    }
    static boolean tracked(BlockState s){return stage(s)>=0;}
    static BlockState withStage(BlockState s,int stage){
        if(s.hasProperty(WallTorchBlock.FACING))
            return WALL[stage].defaultBlockState().setValue(WallTorchBlock.FACING,s.getValue(WallTorchBlock.FACING));
        return FLOOR[stage].defaultBlockState();
    }
    private static class Floor extends TorchBlock {
        Floor(BlockBehaviour.Properties p){super(ParticleTypes.FLAME,p);}
        @Override public void animateTick(BlockState s,Level l,BlockPos pos,RandomSource r){
            int stage=stage(s);
            if(stage==1 || (stage==2&&r.nextBoolean()) || (stage==3&&r.nextInt(8)==0))super.animateTick(s,l,pos,r);
        }
    }
    private static class Wall extends WallTorchBlock {
        Wall(BlockBehaviour.Properties p){super(ParticleTypes.FLAME,p);}
        @Override public void animateTick(BlockState s,Level l,BlockPos pos,RandomSource r){
            int stage=stage(s);
            if(stage==1 || (stage==2&&r.nextBoolean()) || (stage==3&&r.nextInt(8)==0))super.animateTick(s,l,pos,r);
        }
    }
}
