package com.fissioncore.block;

import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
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

/**
 * Reactor heat port: a flanged thermal socket placed anywhere on the outer shell of the 4x4xH reactor
 * (roof, any side wall or floor; at least one). Heat pipes connect to it from any of the 6 sides.
 * Once the multiblock is formed it is linked to the controller and exchanges the core's heat with adjacent
 * {@link HeatPipeBlock}s. Right-click opens the port's own GUI (never the controller's). FACING = the side the copper socket points to (towards the player when placed).
 */
public class ReactorHeatPortBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public ReactorHeatPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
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
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level,
                                                                  BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                  net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!stack.is(net.minecraft.world.item.Items.WATER_BUCKET)) return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorHeatPortBlockEntity hp) {
            if (hp.getController() != null) {
                ReactorBlock.pourCoolant(hp.getController(), stack, player, hand);
            } else {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("fissioncore.status.heat_port_unlinked")
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
            }
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                                   net.minecraft.world.entity.player.Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorHeatPortBlockEntity hp) {
            // the port opens ONLY its own GUI (temperature, throughput, outputs, link, valve)
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                BlockPos ctrl = hp.getController() != null ? hp.getControllerPos() : null;
                sp.openMenu(hp, buf -> {
                    buf.writeBlockPos(pos);
                    buf.writeBoolean(ctrl != null);
                    if (ctrl != null) buf.writeBlockPos(ctrl);
                });
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReactorHeatPortBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.REACTOR_HEAT_PORT.get()) return null;
        return (l, p, s, be) -> ((ReactorHeatPortBlockEntity) be).serverTick();
    }
}
