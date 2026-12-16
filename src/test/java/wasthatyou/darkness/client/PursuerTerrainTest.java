package wasthatyou.darkness.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PursuerTerrainTest implements BlockGetter {
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return 384; }
    @Override public int getMinBuildHeight() { return -64; }

    private GroundContactArm.Surface cast(double x, double y, double to) {
        return PursuerGroundContactIK.cast(this, CollisionContext.empty(), new Vec3(x,y,.5), new Vec3(x,to,.5));
    }

    @Test void realBlockCollidersAcrossStepsSlabsAndGaps() {
        blocks.put(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        blocks.put(new BlockPos(1,0,0), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        blocks.put(new BlockPos(2,0,0), Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        blocks.put(new BlockPos(3,1,0), Blocks.STONE.defaultBlockState());
        blocks.put(new BlockPos(4,0,0), Blocks.WATER.defaultBlockState());
        assertEquals(1, cast(.5,1.5,0).point().y, 1e-7);
        assertEquals(.5, cast(1.5,1.5,0).point().y, 1e-7);
        assertEquals(.5, cast(2.25,1.5,0).point().y, 1e-7);
        assertEquals(1, cast(2.75,1.5,0).point().y, 1e-7);
        assertEquals(2, cast(3.5,2.2,1).point().y, 1e-7);
        assertNull(cast(3.5,1.5,0));
        assertNull(cast(4.5,1.5,0));
        assertNull(cast(5.5,1.5,0));
        assertNull(cast(.5,3,1.2));
        blocks.clear();
        assertNull(cast(.5,1.08,.92));
    }
}
