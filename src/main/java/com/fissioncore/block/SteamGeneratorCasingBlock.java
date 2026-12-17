package com.fissioncore.block;

import com.fissioncore.blockentity.SteamGeneratorBlockEntity;
import com.fissioncore.blockentity.SteamGeneratorCasingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * Pressure-vessel casing of the 3x3xH multiblock steam generator. Connected textures like the reactor casing (merges
 * with other steam generator casings, the steam generator controller and reactor glass). A casing of a formed steam
 * generator is a port of the whole vessel: heat pipes flange onto it (primary loop), Create pipes / buckets fill its
 * secondary water and turbines next to it draw steam.
 */
public class SteamGeneratorCasingBlock extends Block implements EntityBlock {
    public SteamGeneratorCasingBlock(Properties properties) {
        super(properties);
        registerDefaultState(ConnectedTextures.disconnected(stateDefinition.any()));
    }

    public static boolean connects(BlockState s) {
        Block b = s.getBlock();
        return b instanceof SteamGeneratorCasingBlock || b instanceof SteamGeneratorBlock || b instanceof ReactorGlassBlock;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ConnectedTextures.addProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return ConnectedTextures.connectAll(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos(), SteamGeneratorCasingBlock::connects);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return ConnectedTextures.update(state, direction, neighborState, SteamGeneratorCasingBlock::connects);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof SteamGeneratorCasingBlockEntity casing) {
            SteamGeneratorBlockEntity gen = casing.getController();
            if (gen != null && FluidUtil.interactWithFluidHandler(player, hand, gen.getFluidHandler())) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SteamGeneratorCasingBlockEntity casing) {
            SteamGeneratorBlockEntity gen = casing.getController();
            if (gen != null) player.displayClientMessage(gen.getStatusLine(), true);
            else player.displayClientMessage(net.minecraft.network.chat.Component.translatable("fissioncore.steam_generator.casing_unlinked")
                    .withStyle(net.minecraft.ChatFormatting.GRAY), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SteamGeneratorCasingBlockEntity(pos, state);
    }
}
