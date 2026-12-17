package com.fissioncore.block;

import com.fissioncore.blockentity.ReactorFuelLoaderBlockEntity;
import com.fissioncore.multiblock.ReactorFuel;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * FissionCore's own reactor fuel loader ({@code fissioncore:fuel_loader}): sits in the wall opposite the controller at
 * the controller's height (hatch facing outward) and replaces
 * Create: New Age's Reactor Fuel Acceptor. It buffers Create: New Age fuel (nuclear fuel, fuel-tagged items, radioactive
 * thorium); the controller pulls it item by item to top up the {@code fissioncore:reactor_rod} column.
 * <ul>
 *   <li>Hoppers, Create funnels / chutes / belts / any item pipe insert through {@code Capabilities.ItemHandler.BLOCK}
 *       (insert-only, fuel only).</li>
 *   <li>Right-click with fuel: loads the held stack. Sneak + right-click with an empty hand: takes one stack back.
 *       Right-click with an empty hand: shows the contents.</li>
 *   <li>{@link #LOADED} lights the green fuel indicator lamps; comparators read the fill level.</li>
 * </ul>
 */
public class ReactorFuelLoaderBlock extends BaseEntityBlock {
    public static final MapCodec<ReactorFuelLoaderBlock> CODEC = simpleCodec(ReactorFuelLoaderBlock::new);
    public static final BooleanProperty LOADED = BooleanProperty.create("loaded");
    /** The loading hatch faces outward (the loader sits in the wall opposite the controller). */
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

    public ReactorFuelLoaderBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LOADED, false).setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LOADED, FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!ReactorFuel.isFuel(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorFuelLoaderBlockEntity loader) {
            ItemStack rest = loader.insert(stack.copy());
            int inserted = stack.getCount() - rest.getCount();
            if (inserted > 0) {
                Component name = stack.getHoverName();
                if (!player.getAbilities().instabuild) stack.shrink(inserted);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.7F);
                player.displayClientMessage(Component.translatable("fissioncore.message.loader_inserted", inserted, name,
                        loader.totalItems()).withStyle(ChatFormatting.GREEN), true);
            } else {
                player.displayClientMessage(Component.translatable("fissioncore.message.loader_full").withStyle(ChatFormatting.GOLD), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorFuelLoaderBlockEntity loader) {
            if (player.isShiftKeyDown()) {
                ItemStack taken = loader.extractStack();
                if (!taken.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(taken);
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 0.7F);
                }
            }
            if (loader.totalItems() <= 0) {
                player.displayClientMessage(Component.translatable("fissioncore.message.loader_empty").withStyle(ChatFormatting.GRAY), true);
            } else {
                player.displayClientMessage(Component.translatable("fissioncore.message.loader_contents", loader.totalItems(),
                        loader.totalFuelTicks(), loader.totalFuelTicks() / 1200).withStyle(ChatFormatting.YELLOW), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ReactorFuelLoaderBlockEntity loader ? loader.comparatorLevel() : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ReactorFuelLoaderBlockEntity loader) {
            loader.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReactorFuelLoaderBlockEntity(pos, state);
    }
}
