package com.fissioncore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Heavy forged armor plate of the 3x3xH reactor (floor, walls, roof). Connected textures: merges seamlessly with
 * neighbouring casing blocks and the Reactor Controller; the riveted hazard frame appears only on the outer perimeter.
 */
public class ReactorCasingBlock extends Block {
    public ReactorCasingBlock(Properties properties) {
        super(properties);
        registerDefaultState(ConnectedTextures.disconnected(stateDefinition.any()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ConnectedTextures.addProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return ConnectedTextures.connectAll(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos(), ConnectedTextures::isShell);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return ConnectedTextures.update(state, direction, neighborState, ConnectedTextures::isShell);
    }
}
