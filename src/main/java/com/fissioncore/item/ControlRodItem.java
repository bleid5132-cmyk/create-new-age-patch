package com.fissioncore.item;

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

import java.util.List;

/** Boron-cadmium control rod: right-click a reactor to insert rods +10%, sneak + right-click to withdraw -10%. */
public class ControlRodItem extends Item {
    public ControlRodItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        ReactorBlockEntity reactor = ReactorItemHelper.reactorAt(ctx);
        if (reactor == null) return InteractionResult.PASS;
        if (!ctx.getLevel().isClientSide) {
            Player player = ctx.getPlayer();
            boolean withdraw = player != null && player.isShiftKeyDown();
            reactor.adjustControlRods(withdraw ? -ReactorPhysics.CONTROL_ROD_STEP : ReactorPhysics.CONTROL_ROD_STEP);
            if (player != null) player.displayClientMessage(Component.translatable("fissioncore.message.control_rods",
                    reactor.getControlRodInsertion()).withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fissioncore.tooltip.control_rod").withStyle(ChatFormatting.GRAY));
    }
}
