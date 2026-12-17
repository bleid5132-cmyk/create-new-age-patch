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

/** Pylon head with steel crossarms and porcelain insulators; HV wires are strung between tops. */
public class PylonTopBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape CORE = Shapes.or(Block.box(2, 0, 2, 14, 2, 14), Block.box(6, 0, 6, 10, 15, 10));
    private static final VoxelShape ARM_X = Shapes.or(CORE, Block.box(0, 11, 6.5, 16, 13.5, 9.5));
    private static final VoxelShape ARM_Z = Shapes.or(CORE, Block.box(6.5, 11, 0, 9.5, 13.5, 16));

    public PylonTopBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // FACING = direction the line runs (where the player looks); crossarms are perpendicular to it.
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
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
        // crossarm runs along facing.getClockWise(): NORTH/SOUTH -> X axis, EAST/WEST -> Z axis
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ARM_X : ARM_Z;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PylonTopBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PylonRegistry.PYLON_TOP_BE.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<PylonTopBlockEntity>) (l, p, s, be) -> be.serverTick();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide) disconnectLines(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Shift + right-click with a Create wrench disconnects the lines (instead of picking the head up). */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide) disconnectLines(level, context.getClickedPos(), context.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Removes every line of this pylon (and the reverse links), refunding one HV wire per line. */
    public static void disconnectLines(Level level, BlockPos pos, @Nullable Player player) {
        if (!(level.getBlockEntity(pos) instanceof PylonTopBlockEntity top)) return;
        int n = top.disconnectAll();
        if (player == null) {
            if (n > 0) Block.popResource(level, pos, new ItemStack(PylonRegistry.HV_WIRE.get(), n));
            return;
        }
        if (n <= 0) {
            player.displayClientMessage(Component.translatable("createnewagepatch.hv_wire.no_lines"), true);
            return;
        }
        if (!player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(new ItemStack(PylonRegistry.HV_WIRE.get(), n));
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
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof PylonTopBlockEntity top) {
            int n = top.disconnectAll();
            if (n > 0) Block.popResource(level, pos, new ItemStack(PylonRegistry.HV_WIRE.get(), n));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        PylonNetwork.bump();
    }
}
