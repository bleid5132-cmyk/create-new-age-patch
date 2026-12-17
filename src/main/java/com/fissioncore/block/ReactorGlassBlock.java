package com.fissioncore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Reinforced reactor glass with connected textures: touching glass blocks cull their shared faces and drop the
 * steel frame on shared edges, so any window (1x1, 1x3, 2x2 ...) is one seamless pane with a bolted outer frame.
 */
public class ReactorGlassBlock extends TransparentBlock {
    /** Lit by the controller while the reactor generates (block light 9, the core glows through the windows). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

    public ReactorGlassBlock(Properties properties) {
        super(properties);
        registerDefaultState(ConnectedTextures.disconnected(stateDefinition.any()).setValue(LIT, false));
    }

    private static boolean connects(BlockState s) {
        return s.getBlock() instanceof ReactorGlassBlock;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ConnectedTextures.addProperties(builder);
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return ConnectedTextures.connectAll(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos(), ReactorGlassBlock::connects);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return ConnectedTextures.update(state, direction, neighborState, ReactorGlassBlock::connects);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
        return adjacent.getBlock() instanceof ReactorGlassBlock || super.skipRendering(state, adjacent, side);
    }
}
