package com.fissioncore.block;

import com.fissioncore.blockentity.WaterRadiatorBlockEntity;
import com.fissioncore.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Translucent industrial water radiator: pulls heat out of adjacent heat pipes (all 6 sides) and dumps it into the air.
 * Connected textures: touching radiators merge into one radiator bank (continuous fins, frame only on the outside).
 * Empty-hand right-click shows its live status.
 */
public class WaterRadiatorBlock extends Block implements EntityBlock {
    public WaterRadiatorBlock(Properties properties) {
        super(properties);
        registerDefaultState(ConnectedTextures.disconnected(stateDefinition.any()));
    }

    private static boolean connects(BlockState s) {
        return s.getBlock() instanceof WaterRadiatorBlock;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ConnectedTextures.addProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return ConnectedTextures.connectAll(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos(), WaterRadiatorBlock::connects);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return ConnectedTextures.update(state, direction, neighborState, WaterRadiatorBlock::connects);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
        return adjacent.getBlock() instanceof WaterRadiatorBlock || super.skipRendering(state, adjacent, side);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WaterRadiatorBlockEntity r) {
            player.displayClientMessage(r.getStatusLine(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WaterRadiatorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.WATER_RADIATOR.get()) return null;
        return (l, p, s, be) -> ((WaterRadiatorBlockEntity) be).serverTick();
    }
}
