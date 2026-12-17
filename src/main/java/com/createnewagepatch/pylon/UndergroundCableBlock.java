package com.createnewagepatch.pylon;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Underground Power Line Cable block: laid block-by-block in the ground like rails/conduits with
 * zero air gaps. Connects directly to adjacent underground cables, pylon bases, power-line connectors,
 * and power-line transformers, and NEVER connects to dynamos or standard FE blocks.
 * Supports Create-style encasing with Andesite, Brass, or Copper Casing (removable via empty-hand RMB or Wrench).
 */
public class UndergroundCableBlock extends Block implements EntityBlock, IWrenchable {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty ENERGIZED = BooleanProperty.create("energized");
    public static final EnumProperty<CableCasing> CASING = EnumProperty.create("casing", CableCasing.class);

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
                .setValue(ENERGIZED, false)
                .setValue(CASING, CableCasing.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, ENERGIZED, CASING);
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
        if (state.getValue(CASING).isEncased()) {
            return Shapes.block();
        }
        int mask = (state.getValue(NORTH) ? 1 : 0)
                | (state.getValue(SOUTH) ? 2 : 0)
                | (state.getValue(EAST) ? 4 : 0)
                | (state.getValue(WEST) ? 8 : 0)
                | (state.getValue(UP) ? 16 : 0)
                | (state.getValue(DOWN) ? 32 : 0);
        return SHAPE_CACHE[mask];
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.getValue(CASING).isEncased()) {
            CableCasing target = CableCasing.fromItemStack(stack);
            if (target.isEncased()) {
                if (!level.isClientSide) {
                    level.setBlock(pos, state.setValue(CASING, target), Block.UPDATE_ALL);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(CASING).isEncased()) {
            stripCasing(state, level, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (state.getValue(CASING).isEncased()) {
            stripCasing(state, context.getLevel(), context.getClickedPos(), context.getPlayer());
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return IWrenchable.super.onWrenched(state, context);
    }

    private static void stripCasing(BlockState state, Level level, BlockPos pos, @Nullable Player player) {
        if (level.isClientSide) return;
        CableCasing current = state.getValue(CASING);
        if (!current.isEncased()) return;
        level.setBlock(pos, state.setValue(CASING, CableCasing.NONE), Block.UPDATE_ALL);
        ItemStack drop = current.toItemStack();
        if (!drop.isEmpty()) {
            if (player == null) {
                Block.popResource(level, pos, drop);
            } else if (!player.getAbilities().instabuild) {
                player.getInventory().placeItemBackInInventory(drop);
            }
        }
        level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(CASING).isEncased()) {
            level.setBlock(pos, state.setValue(CASING, CableCasing.NONE), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
        }
        return super.playerWillDestroy(level, pos, state, player);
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
            if (!level.isClientSide && state.getValue(CASING).isEncased()) {
                ItemStack drop = state.getValue(CASING).toItemStack();
                if (!drop.isEmpty()) {
                    Block.popResource(level, pos, drop);
                }
            }
            PowerLineChunkLoader.unregisterCable(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!state.is(newState.getBlock())) {
            PylonNetwork.bump();
        }
    }
}
