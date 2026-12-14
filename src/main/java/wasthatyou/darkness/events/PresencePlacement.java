package wasthatyou.darkness.events;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Placement orientation for the supported inventory block types. */
final class PresencePlacement {
    static BlockState orient(BlockState state,Direction look,Direction face){
        if(state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            state=state.setValue(BlockStateProperties.HORIZONTAL_FACING,look.getOpposite());
        else if(state.hasProperty(BlockStateProperties.FACING))
            state=state.setValue(BlockStateProperties.FACING,look.getOpposite());
        if(state.hasProperty(BlockStateProperties.AXIS))
            state=state.setValue(BlockStateProperties.AXIS,face.getAxis());
        return state;
    }
}
