package com.createnewagepatch.pylon;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Underground Power Line Cable block: laid block-by-block in the ground like rails/conduits with
 * zero air gaps. Connects directly to adjacent underground cables, pylon bases, power-line connectors,
 * and power-line transformers, and NEVER connects to dynamos or standard FE blocks.
 */
public class UndergroundCableBlock extends Block implements EntityBlock, IWrenchable {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty ENERGIZED = BooleanProperty.create("energized");

    private static final VoxelShape CORE = Block.box(4.5, 4.5, 4.5, 11.5, 11.5, 11.5);
    private static final VoxelShape ARM_NORTH = Block.box(5.0, 5.0, 0.0, 11.0, 11.0, 5.0);
    private static final VoxelShape ARM_SOUTH = Block.box(5.0, 5.0, 11.0, 11.0, 11.0, 16.0);
    private static final VoxelShape ARM_WEST = Block.box(0.0, 5.0, 5.0, 5.0, 11.0, 11.0);
    private static final VoxelShape ARM_EAST = Block.box(11.0, 5.0, 5.0, 16.0, 11.0, 11.0);
    private static final VoxelShape ARM_UP = Block.box(5.0, 11.0, 5.0, 11.0, 16.0, 11.0);
    private static final VoxelShape ARM_DOWN = Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0);

    private static final VoxelShape[] SHAPE_CACHE = buildShapeCache();

    private static VoxelShape[] buildShapeCache() {
        VoxelShape[] cache = new VoxelShape[64];
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape s = CORE;
            if ((mask & 1) != 0) s = Shapes.or(s, ARM_NORTH);
            if ((mask & 2) != 0) s = Shapes.or(s, ARM_SOUTH);
            if ((mask & 4) != 0) s = Shapes.or(s, ARM_EAST);
            if ((mask & 8) != 0) s = Shapes.or(s, ARM_WEST);
            if ((mask & 16) != 0) s = Shapes.or(s, ARM_UP);
            if ((mask & 32) != 0) s = Shapes.or(s, ARM_DOWN);
            cache[mask] = s;
        }
        return cache;
    }

    public UndergroundCableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(SOUTH, false)
                .setValue(EAST, false)
                .setValue(WEST, false)
                .setValue(UP, false)
                .setValue(DOWN, false)
                .setValue(ENERGIZED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, ENERGIZED);
    }

    /** Strictly connects only to power-line infrastructure; NEVER to dynamos or standard FE blocks. */
    public static boolean canConnectTo(BlockState state) {
        Block b = state.getBlock();
        return b instanceof UndergroundCableBlock
                || b instanceof PylonBaseBlock
                || b instanceof HvConnectorBlock
                || b instanceof PylonTransformerBlock;
    }

    public static BooleanProperty propertyFor(Direction dir) {
        return switch (dir) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.values()) {
            state = state.setValue(propertyFor(dir), canConnectTo(level.getBlockState(pos.relative(dir))));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(propertyFor(dir), canConnectTo(neighborState));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int mask = (state.getValue(NORTH) ? 1 : 0)
                | (state.getValue(SOUTH) ? 2 : 0)
                | (state.getValue(EAST) ? 4 : 0)
                | (state.getValue(WEST) ? 8 : 0)
                | (state.getValue(UP) ? 16 : 0)
                | (state.getValue(DOWN) ? 32 : 0);
        return SHAPE_CACHE[mask];
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new UndergroundCableBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PylonRegistry.UNDERGROUND_CABLE_BE.get()) return null;
        return (lvl, pos, st, be) -> ((UndergroundCableBlockEntity) be).serverTick();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(state.getBlock())) {
            PowerLineChunkLoader.registerCable(level, pos);
            PylonNetwork.bump();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            PowerLineChunkLoader.unregisterCable(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!state.is(newState.getBlock())) {
            PylonNetwork.bump();
        }
    }
}
