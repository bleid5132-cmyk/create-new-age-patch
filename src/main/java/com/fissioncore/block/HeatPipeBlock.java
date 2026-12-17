package com.fissioncore.block;

import com.fissioncore.blockentity.HeatPipeBlockEntity;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.equipment.wrench.WrenchItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * Heat pipe with Create Fluid Pipe proportions: 8x8 tube ([4..12]), 10x10 flanged rims ([3..13], 2 px) where the pipe
 * meets a heat device, seamless tube between pipes, elbow / T / cross junctions.
 * <ul>
 *   <li>Connects automatically on all 6 sides to heat pipes (PIPE) and to any heat device (FLANGE): reactor
 *       controller, floor heat port, steam generator, water radiator or any block entity implementing {@link IHeatNode}.
 *       Create fluid pipes are deliberately NOT joined: they carry fluids, a heat pipe carries heat only.</li>
 *   <li>Create Wrench: right-click toggles WINDOWED (glass pipe, the steam / heat stream inside becomes visible);
 *       sneak + wrench dismantles.</li>
 *   <li>Waterloggable: a pipe in water and every adjacent water block cool it (see {@link HeatPipeBlockEntity}).</li>
 * </ul>
 */
public class HeatPipeBlock extends Block implements EntityBlock, SimpleWaterloggedBlock, IWrenchable {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final BooleanProperty WINDOWED = BooleanProperty.create("windowed");
    public static final EnumProperty<HeatLevel> HEAT_LEVEL = EnumProperty.create("heat_level", HeatLevel.class);
    public static final EnumProperty<PipeConnection> NORTH = EnumProperty.create("north", PipeConnection.class);
    public static final EnumProperty<PipeConnection> SOUTH = EnumProperty.create("south", PipeConnection.class);
    public static final EnumProperty<PipeConnection> EAST = EnumProperty.create("east", PipeConnection.class);
    public static final EnumProperty<PipeConnection> WEST = EnumProperty.create("west", PipeConnection.class);
    public static final EnumProperty<PipeConnection> UP = EnumProperty.create("up", PipeConnection.class);
    public static final EnumProperty<PipeConnection> DOWN = EnumProperty.create("down", PipeConnection.class);

    public static final Map<Direction, EnumProperty<PipeConnection>> PROPERTY_BY_DIRECTION = new EnumMap<>(Direction.class);

    static {
        PROPERTY_BY_DIRECTION.put(Direction.NORTH, NORTH);
        PROPERTY_BY_DIRECTION.put(Direction.SOUTH, SOUTH);
        PROPERTY_BY_DIRECTION.put(Direction.EAST, EAST);
        PROPERTY_BY_DIRECTION.put(Direction.WEST, WEST);
        PROPERTY_BY_DIRECTION.put(Direction.UP, UP);
        PROPERTY_BY_DIRECTION.put(Direction.DOWN, DOWN);
    }

    // ---------------------------------------------------------------- shapes (Create fluid pipe proportions)
    private static final VoxelShape CORE = Block.box(4, 4, 4, 12, 12, 12);
    private static final Map<Direction, VoxelShape> ARMS = new EnumMap<>(Direction.class);
    private static final Map<Direction, VoxelShape> RIMS = new EnumMap<>(Direction.class);

    static {
        ARMS.put(Direction.NORTH, Block.box(4, 4, 0, 12, 12, 4));
        ARMS.put(Direction.SOUTH, Block.box(4, 4, 12, 12, 12, 16));
        ARMS.put(Direction.WEST, Block.box(0, 4, 4, 4, 12, 12));
        ARMS.put(Direction.EAST, Block.box(12, 4, 4, 16, 12, 12));
        ARMS.put(Direction.DOWN, Block.box(4, 0, 4, 12, 4, 12));
        ARMS.put(Direction.UP, Block.box(4, 12, 4, 12, 16, 12));
        RIMS.put(Direction.NORTH, Block.box(3, 3, 0, 13, 13, 2));
        RIMS.put(Direction.SOUTH, Block.box(3, 3, 14, 13, 13, 16));
        RIMS.put(Direction.WEST, Block.box(0, 3, 3, 2, 13, 13));
        RIMS.put(Direction.EAST, Block.box(14, 3, 3, 16, 13, 13));
        RIMS.put(Direction.DOWN, Block.box(3, 0, 3, 13, 2, 13));
        RIMS.put(Direction.UP, Block.box(3, 14, 3, 13, 16, 13));
    }

    private static final VoxelShape[] SHAPES = new VoxelShape[729];

    static {
        for (int code = 0; code < 729; code++) {
            VoxelShape shape = CORE;
            int c = code;
            for (Direction d : Direction.values()) {
                int v = c % 3;
                c /= 3;
                if (v >= 1) shape = Shapes.or(shape, ARMS.get(d));
                if (v == 2) shape = Shapes.or(shape, RIMS.get(d));
            }
            SHAPES[code] = shape.optimize();
        }
    }

    public HeatPipeBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(HEAT_LEVEL, HeatLevel.COLD).setValue(WATERLOGGED, false)
                .setValue(WINDOWED, false);
        for (EnumProperty<PipeConnection> p : PROPERTY_BY_DIRECTION.values()) state = state.setValue(p, PipeConnection.NONE);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, HEAT_LEVEL, WATERLOGGED, WINDOWED);
    }

    public static boolean isConnected(BlockState state, Direction side) {
        return state.hasProperty(NORTH) && state.getValue(PROPERTY_BY_DIRECTION.get(side)).connected();
    }

    /** How this pipe joins the neighbour on {@code side}. */
    public static PipeConnection connectionTo(BlockGetter level, BlockPos pos, Direction side, BlockState neighbor) {
        Block b = neighbor.getBlock();
        if (b instanceof HeatPipeBlock) return PipeConnection.PIPE;
        if (b instanceof ReactorBlock || b instanceof ReactorHeatPortBlock || b instanceof SteamGeneratorBlock
                || b instanceof WaterRadiatorBlock) return PipeConnection.FLANGE;
        BlockEntity be = level.getBlockEntity(pos.relative(side));
        if (be instanceof IHeatNode node && !(be instanceof HeatPipeBlockEntity) && node.canConnectHeat(side.getOpposite())) {
            return PipeConnection.FLANGE;
        }
        return PipeConnection.NONE;
    }

    /** Recomputes all 6 sides (used on placement and by the block entity to repair pre-0.2.1 states). */
    public static BlockState withConnections(BlockState state, BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(d), connectionTo(level, pos, d, level.getBlockState(pos.relative(d))));
        }
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = defaultBlockState().setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        return withConnections(state, level, pos);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return state.setValue(PROPERTY_BY_DIRECTION.get(direction), connectionTo(level, pos, direction, neighborState));
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int code = 0, mul = 1;
        for (Direction d : Direction.values()) {
            code += state.getValue(PROPERTY_BY_DIRECTION.get(d)).ordinal() * mul;
            mul *= 3;
        }
        return SHAPES[code];
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }

    // ---------------------------------------------------------------- Create wrench

    /** Right-click with a Create Wrench: toggle the glass window mode (every click, anywhere on the pipe). */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(WINDOWED), 3);
            IWrenchable.playRotateSound(level, pos);
            if (level.getBlockEntity(pos) instanceof HeatPipeBlockEntity pipe) pipe.syncNow();
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        // Let held items (wrench, more pipes to place ...) act; an empty hand shows the status line.
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.getItem() instanceof WrenchItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HeatPipeBlockEntity pipe) {
            player.displayClientMessage(pipe.getStatusLine(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HeatPipeBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.HEAT_PIPE.get()) return null;
        return (l, p, s, be) -> ((HeatPipeBlockEntity) be).serverTick();
    }
}
