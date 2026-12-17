package com.createnewagepatch.pylon;

import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Dedicated power-line wire: right-click any two endpoints (pylon tops, forks, or connectors, max 35 blocks apart). */
public class HvWireItem extends Item {
    private static final String KEY_POS = "PylonStart";
    private static final String KEY_DIM = "PylonDim";

    public HvWireItem(Properties properties) {
        super(properties);
    }

    @Nullable
    private static CompoundTag selection(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        return tag.contains(KEY_POS) ? tag : null;
    }

    private static void select(ItemStack stack, Level level, BlockPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putLong(KEY_POS, pos.asLong());
        tag.putString(KEY_DIM, level.dimension().location().toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void clear(ItemStack stack) {
        stack.remove(DataComponents.CUSTOM_DATA);
    }

    private static String f1(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static boolean isEndpointBlock(Block b) {
        return b instanceof PylonTopBlock
                || b instanceof PylonForkBlock
                || b instanceof HvConnectorBlock
                || b instanceof PylonTransformerBlock;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (!isEndpointBlock(level.getBlockState(pos).getBlock())) {
            if (player != null && player.isShiftKeyDown() && selection(stack) != null) {
                if (!level.isClientSide) {
                    clear(stack);
                    player.displayClientMessage(Component.translatable("createnewagepatch.hv_wire.cleared"), true);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof IHvEndpoint here)) return InteractionResult.FAIL;

        // Shift + right-click an endpoint with the wire: disconnect all its lines.
        if (player != null && player.isShiftKeyDown()) {
            clear(stack);
            HvConnectorBlock.disconnectLines(level, pos, player);
            return InteractionResult.CONSUME;
        }

        CompoundTag sel = selection(stack);
        String dim = level.dimension().location().toString();
        if (sel == null || !dim.equals(sel.getString(KEY_DIM))) {
            if (sel != null) message(player, Component.translatable("createnewagepatch.hv_wire.other_dimension"));
            select(stack, level, pos);
            message(player, Component.translatable("createnewagepatch.hv_wire.first", pos.getX(), pos.getY(), pos.getZ()));
            level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 0.8F, 1.2F);
            return InteractionResult.CONSUME;
        }

        BlockPos start = BlockPos.of(sel.getLong(KEY_POS));
        if (start.equals(pos)) {
            message(player, Component.translatable("createnewagepatch.hv_wire.same"));
            return InteractionResult.CONSUME;
        }
        if (!level.isLoaded(start) || !(level.getBlockEntity(start) instanceof IHvEndpoint first)) {
            select(stack, level, pos);
            message(player, Component.translatable("createnewagepatch.hv_wire.first_missing"));
            message(player, Component.translatable("createnewagepatch.hv_wire.first", pos.getX(), pos.getY(), pos.getZ()));
            return InteractionResult.CONSUME;
        }
        double dist = Math.sqrt(start.distSqr(pos));
        if (dist > PylonNetwork.MAX_WIRE_LENGTH) {
            message(player, Component.translatable("createnewagepatch.hv_wire.too_far", f1(dist), (int) PylonNetwork.MAX_WIRE_LENGTH)
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.CONSUME;
        }
        if (first.isConnectedTo(pos) || here.isConnectedTo(start)) {
            message(player, Component.translatable("createnewagepatch.hv_wire.already").withStyle(ChatFormatting.RED));
            return InteractionResult.CONSUME;
        }
        if (first.getConnections().size() >= first.getMaxLines() || here.getConnections().size() >= here.getMaxLines()) {
            message(player, Component.translatable("createnewagepatch.hv_wire.full", PylonNetwork.MAX_LINES_PER_TOP).withStyle(ChatFormatting.RED));
            return InteractionResult.CONSUME;
        }
        first.addConnection(pos);
        here.addConnection(start);
        clear(stack);
        if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
        level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.25F, 1.8F);
        message(player, Component.translatable("createnewagepatch.hv_wire.connected", f1(dist)).withStyle(ChatFormatting.GREEN));
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && selection(stack) != null) {
            if (!level.isClientSide) {
                clear(stack);
                player.displayClientMessage(Component.translatable("createnewagepatch.hv_wire.cleared"), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    private static void message(@Nullable Player player, Component text) {
        if (player != null) player.displayClientMessage(text, true);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return selection(stack) != null || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("createnewagepatch.hv_wire.tooltip", (int) PylonNetwork.MAX_WIRE_LENGTH).withStyle(ChatFormatting.GRAY));
        CompoundTag sel = selection(stack);
        if (sel != null) {
            BlockPos p = BlockPos.of(sel.getLong(KEY_POS));
            tooltip.add(Component.translatable("createnewagepatch.hv_wire.tooltip_selected", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.GOLD));
        }
    }
}
