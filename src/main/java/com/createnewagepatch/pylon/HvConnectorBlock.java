package com.createnewagepatch.pylon;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Dedicated power-line connector in Create style: mounts flush on any face of a pylon base, accumulator, or FE machine
 * and links directly via {@link HvWireItem} to pylon tops, forks, and other connectors with bidirectional FE transfer.
 * Supports Create-style encasing with Andesite, Brass, or Copper Casing to hide the connector and its wire spans inside walls.
 */
public class HvConnectorBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** True when the connector is mounted on a face of a {@link PylonBaseBlock}; selects the seamless base model. */
    public static final BooleanProperty ATTACHED_TO_BASE = BooleanProperty.create("attached_to_base");
    public static final EnumProperty<CableCasing> CASING = EnumProperty.create("casing", CableCasing.class);

    private static final VoxelShape SHAPE_UP = Shapes.or(
            Block.box(1, 0, 1, 15, 1.25, 15),
            Block.box(2, 1.25, 2, 14, 4.75, 14),
            Block.box(4.5, 4.75, 4.5, 11.5, 12.75, 11.5),
            Block.box(6, 12.75, 6, 10, 15.25, 10));
    private static final VoxelShape SHAPE_DOWN = Shapes.or(
            Block.box(1, 14.75, 1, 15, 16, 15),
            Block.box(2, 11.25, 2, 14, 14.75, 14),
            Block.box(4.5, 3.25, 4.5, 11.5, 11.25, 11.5),
            Block.box(6, 0.75, 6, 10, 3.25, 10));
    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(1, 1, 14.75, 15, 15, 16),
            Block.box(2, 2, 11.25, 14, 14, 14.75),
            Block.box(4.5, 4.5, 3.25, 11.5, 11.5, 11.25),
            Block.box(6, 6, 0.75, 10, 10, 3.25));
    private static final VoxelShape SHAPE_SOUTH = Shapes.or(
            Block.box(1, 1, 0, 15, 15, 1.25),
            Block.box(2, 2, 1.25, 14, 14, 4.75),
            Block.box(4.5, 4.5, 4.75, 11.5, 11.5, 12.75),
            Block.box(6, 6, 12.75, 10, 10, 15.25));
    private static final VoxelShape SHAPE_EAST = Shapes.or(
            Block.box(0, 1, 1, 1.25, 15, 15),
            Block.box(1.25, 2, 2, 4.75, 14, 14),
            Block.box(4.75, 4.5, 4.5, 12.75, 11.5, 11.5),
            Block.box(12.75, 6, 6, 15.25, 10, 10));
    private static final VoxelShape SHAPE_WEST = Shapes.or(
            Block.box(14.75, 1, 1, 16, 15, 15),
            Block.box(11.25, 2, 2, 14.75, 14, 14),
            Block.box(3.25, 4.5, 4.5, 11.25, 11.5, 11.5),
            Block.box(0.75, 6, 6, 3.25, 10, 10));

    public HvConnectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.UP)
                .setValue(ATTACHED_TO_BASE, false)
                .setValue(CASING, CableCasing.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ATTACHED_TO_BASE, CASING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getClickedFace());
        return state.setValue(ATTACHED_TO_BASE, isOnPylonBase(state, context.getLevel(), context.getClickedPos()));
    }

    /** True if the block the connector is mounted on (behind its FACING) is a Power Pylon Base. */
    public static boolean isOnPylonBase(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        return level.getBlockState(pos.relative(facing.getOpposite())).getBlock() instanceof PylonBaseBlock;
    }

    /** Re-syncs {@code attached_to_base} (also upgrades connectors saved before v1.2.7). Called from the server tick. */
    public static void refreshAttachment(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof HvConnectorBlock)) return;
        boolean attached = isOnPylonBase(state, level, pos);
        if (state.getValue(ATTACHED_TO_BASE) != attached) {
            level.setBlock(pos, state.setValue(ATTACHED_TO_BASE, attached), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (direction == state.getValue(FACING).getOpposite()) {
            return state.setValue(ATTACHED_TO_BASE, neighbourState.getBlock() instanceof PylonBaseBlock);
        }
        return state;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(CASING).isEncased()) {
            return Shapes.block();
        }
        return switch (state.getValue(FACING)) {
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_UP;
        };
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(CASING).isEncased();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HvConnectorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PylonRegistry.HV_CONNECTOR_BE.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<HvConnectorBlockEntity>) (l, p, s, be) -> be.serverTick();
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
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) disconnectLines(level, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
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

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide) disconnectLines(level, context.getClickedPos(), context.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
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

    public static void disconnectLines(Level level, BlockPos pos, @Nullable Player player) {
        if (!(level.getBlockEntity(pos) instanceof IHvEndpoint ep)) return;
        int n = ep.disconnectAll();
        if (player == null) {
            if (n > 0) Block.popResource(level, pos, new ItemStack(PylonRegistry.HV_WIRE.get(), n));
            return;
        }
        if (n <= 0) {
            player.displayClientMessage(Component.translatable("createnewagepatch.hv_wire.no_lines"), true);
            return;
        }
        if (!player.getAbilities().instabuild) {
            player.getInventory().placeItemBackInInventory(new ItemStack(PylonRegistry.HV_WIRE.get(), n));
        }
        level.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1.0F, 0.8F);
        player.displayClientMessage(Component.translatable("createnewagepatch.hv_wire.disconnected", n), true);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(state.getBlock())) {
            PylonNetwork.bump();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            if (state.getValue(CASING).isEncased()) {
                ItemStack drop = state.getValue(CASING).toItemStack();
                if (!drop.isEmpty()) {
                    Block.popResource(level, pos, drop);
                }
            }
            if (level.getBlockEntity(pos) instanceof HvConnectorBlockEntity conn) {
                int n = conn.disconnectAll();
                if (n > 0) Block.popResource(level, pos, new ItemStack(PylonRegistry.HV_WIRE.get(), n));
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!state.is(newState.getBlock())) {
            PylonNetwork.bump();
        }
    }
}
