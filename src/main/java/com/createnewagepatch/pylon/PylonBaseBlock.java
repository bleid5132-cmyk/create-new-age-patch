package com.createnewagepatch.pylon;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ground block of a power pylon: FE input/output on every side, linked up through the sections to the top.
 * <p>
 * When a Power Line Connector ({@link HvConnectorBlock}) is mounted on one of its faces, the matching
 * {@code conn_*} property turns on and the multipart blockstate adds connecting geometry
 * ({@code pylon_base_connector_side/up/down}) that grows the base out to the block boundary, where the
 * connector's seamless {@code hv_connector_base} variant continues with the identical cross-section.
 * With no connector attached every property is {@code false} and the base renders exactly as before.
 */
public class PylonBaseBlock extends Block implements EntityBlock, IWrenchable {
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(1, 3, 1, 15, 16, 15));

    public static final BooleanProperty CONN_NORTH = BooleanProperty.create("conn_north");
    public static final BooleanProperty CONN_SOUTH = BooleanProperty.create("conn_south");
    public static final BooleanProperty CONN_EAST = BooleanProperty.create("conn_east");
    public static final BooleanProperty CONN_WEST = BooleanProperty.create("conn_west");
    public static final BooleanProperty CONN_UP = BooleanProperty.create("conn_up");
    public static final BooleanProperty CONN_DOWN = BooleanProperty.create("conn_down");

    private static final Map<Direction, BooleanProperty> CONN = new EnumMap<>(Direction.class);

    static {
        CONN.put(Direction.NORTH, CONN_NORTH);
        CONN.put(Direction.SOUTH, CONN_SOUTH);
        CONN.put(Direction.EAST, CONN_EAST);
        CONN.put(Direction.WEST, CONN_WEST);
        CONN.put(Direction.UP, CONN_UP);
        CONN.put(Direction.DOWN, CONN_DOWN);
    }

    public PylonBaseBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (BooleanProperty p : CONN.values()) state = state.setValue(p, false);
        registerDefaultState(state);
    }

    public static BooleanProperty connProperty(Direction dir) {
        return CONN.get(dir);
    }

    /** True if {@code neighbour} is a Power Line Connector mounted onto the face of the base that looks toward it. */
    public static boolean isMountedConnector(BlockState neighbour, Direction dirFromBase) {
        return neighbour.getBlock() instanceof HvConnectorBlock
                && neighbour.hasProperty(HvConnectorBlock.FACING)
                && neighbour.getValue(HvConnectorBlock.FACING) == dirFromBase;
    }

    /** Recomputes all six {@code conn_*} properties from the neighbouring blocks. */
    public static BlockState withConnections(BlockState state, BlockGetter level, BlockPos pos) {
        if (!(state.getBlock() instanceof PylonBaseBlock)) return state;
        for (Direction dir : Direction.values()) {
            boolean mounted = isMountedConnector(level.getBlockState(pos.relative(dir)), dir);
            state = state.setValue(CONN.get(dir), mounted);
        }
        return state;
    }

    /**
     * Brings the stored {@code conn_*} flags in line with the neighbours (fixes bases placed in older versions,
     * where the flags default to {@code false}). Called from the block entity server tick.
     */
    public static void refreshConnections(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        BlockState state = level.getBlockState(pos);
        BlockState updated = withConnections(state, level, pos);
        if (updated != state) level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CONN_NORTH, CONN_SOUTH, CONN_EAST, CONN_WEST, CONN_UP, CONN_DOWN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(CONN.get(direction), isMountedConnector(neighbourState, direction));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = state;
        for (Direction dir : Direction.values()) {
            out = out.setValue(CONN.get(rotation.rotate(dir)), state.getValue(CONN.get(dir)));
        }
        return out;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(Direction.NORTH));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PylonBaseBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PylonRegistry.PYLON_BASE_BE.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<PylonBaseBlockEntity>) (l, p, s, be) -> be.serverTick();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        PylonNetwork.bump();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        PylonNetwork.bump();
    }
}
