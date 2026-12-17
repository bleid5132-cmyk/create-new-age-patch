package com.fissioncore.item;

import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.multiblock.ReactorPhysics;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import com.fissioncore.multiblock.IStatusProvider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.Locale;
import java.util.List;

/**
 * Thermal wrench / thermometer. Right-click any FissionCore block: live status in the action bar.
 * Sneak + right-click in the air cycles the mode used on reactors: STATUS, EJECT_ROD, AUTO_SCRAM.
 */
public class ThermalWrenchItem extends Item {
    public enum Mode { STATUS, EJECT_ROD, AUTO_SCRAM }

    public ThermalWrenchItem(Properties properties) {
        super(properties);
    }

    public static Mode getMode(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int i = tag.getInt("Mode");
        Mode[] modes = Mode.values();
        return modes[Math.floorMod(i, modes.length)];
    }

    private static void setMode(ItemStack stack, Mode mode) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putInt("Mode", mode.ordinal());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static Component modeName(Mode mode) {
        return Component.translatable("fissioncore.wrench_mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            Mode next = Mode.values()[(getMode(stack).ordinal() + 1) % Mode.values().length];
            setMode(stack, next);
            player.displayClientMessage(Component.translatable("fissioncore.message.wrench_mode", modeName(next))
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockEntity be = level.getBlockEntity(ctx.getClickedPos());
        if (!(be instanceof IStatusProvider status)) return InteractionResult.PASS;
        Player player = ctx.getPlayer();
        if (!level.isClientSide && player != null) {
            if (be instanceof ReactorBlockEntity reactor) {
                switch (getMode(ctx.getItemInHand())) {
                    case STATUS -> reactor.reportTo(player);
                    case EJECT_ROD -> {
                        ItemStack out = reactor.ejectOne();
                        if (out.isEmpty()) player.displayClientMessage(Component.translatable("fissioncore.message.reactor_empty")
                                .withStyle(ChatFormatting.YELLOW), true);
                        else ReactorItemHelper.give(player, out);
                    }
                    case AUTO_SCRAM -> reactor.toggleAutoScram(player);
                }
            } else if (be instanceof ReactorHeatPortBlockEntity port && port.getController() != null) {
                port.getController().reportTo(player);
                player.displayClientMessage(status.getStatusLine(), true);
            } else {
                player.displayClientMessage(status.getStatusLine(), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fissioncore.tooltip.wrench_mode", modeName(getMode(stack))).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("fissioncore.tooltip.wrench").withStyle(ChatFormatting.GRAY));
    }
}
