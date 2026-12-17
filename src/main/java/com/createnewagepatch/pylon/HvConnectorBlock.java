package com.createnewagepatch.pylon;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Dedicated HV power-line connector in Create style: mounts on any face of an accumulator, pylon base, or FE machine
 * and links directly via {@link HvWireItem} to pylon tops and other HV connectors with bidirectional FE transfer.
 */
public class HvConnectorBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    private static final VoxelShape SHAPE_UP = Shapes.or(
            Block.box(3, 0, 3, 13, 2.5, 13),
            Block.box(4.5, 2.5, 4.5, 11.5, 12.5, 11.5),
            Block.box(6, 12.5, 6, 10, 15.25, 10));
    private static final VoxelShape SHAPE_DOWN = Shapes.or(
            Block.box(3, 13.5, 3, 13, 16, 13),
            Block.box(4.5, 3.5, 4.5, 11.5, 13.5, 11.5),
            Block.box(6, 0.75, 6, 10, 3.5, 10));
    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(3, 3, 13.5, 13, 13, 16),
            Block.box(4.5, 4.5, 3.5, 11.5, 11.5, 13.5),
            Block.box(6, 6, 0.75, 10, 10, 3.5));
    private static final VoxelShape SHAPE_SOUTH = Shapes.or(
            Block.box(3, 3, 0, 13, 13, 2.5),
            Block.box(4.5, 4.5, 2.5, 11.5, 11.5, 12.5),
            Block.box(6, 6, 12.5, 10, 10, 15.25));
    private static final VoxelShape SHAPE_EAST = Shapes.or(
            Block.box(0, 3, 3, 2.5, 13, 13),
            Block.box(2.5, 4.5, 4.5, 12.5, 11.5, 11.5),
            Block.box(12.5, 6, 6, 15.25, 10, 10));
    private static final VoxelShape SHAPE_WEST = Shapes.or(
            Block.box(13.5, 3, 3, 16, 13, 13),
            Block.box(3.5, 4.5, 4.5, 13.5, 11.5, 11.5),
            Block.box(0.75, 6, 6, 3.5, 10, 10));

    public HvConnectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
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
        return true;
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
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide) disconnectLines(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide) disconnectLines(level, context.getClickedPos(), context.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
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
        PylonNetwork.bump();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof HvConnectorBlockEntity conn) {
            int n = conn.disconnectAll();
            if (n > 0) Block.popResource(level, pos, new ItemStack(PylonRegistry.HV_WIRE.get(), n));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        PylonNetwork.bump();
    }
}
