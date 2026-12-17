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
import com.fissioncore.registry.ModItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import java.util.List;

/** LEU-235 fuel rod. Durability = remaining burnup (seconds at full power). Spent rods come out as depleted rods. */
public class UraniumFuelRodItem extends Item {
    public UraniumFuelRodItem(Properties properties) {
        super(properties);
    }

    public static int remainingFuel(ItemStack stack) {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        ReactorBlockEntity reactor = ReactorItemHelper.reactorAt(ctx);
        if (reactor == null) return InteractionResult.PASS;
        if (!ctx.getLevel().isClientSide) {
            Player player = ctx.getPlayer();
            ItemStack stack = ctx.getItemInHand();
            if (reactor.insertFuelRod(remainingFuel(stack))) {
                if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
                if (player != null) player.displayClientMessage(Component.translatable("fissioncore.message.rod_inserted",
                        reactor.getFuelRodCount(), ReactorPhysics.MAX_FUEL_RODS).withStyle(ChatFormatting.GREEN), true);
            } else if (player != null) {
                player.displayClientMessage(Component.translatable("fissioncore.message.reactor_full").withStyle(ChatFormatting.RED), true);
            }
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && stack.getDamageValue() >= stack.getMaxDamage() && entity instanceof Player player
                && player.getInventory().getItem(slot) == stack) {
            player.getInventory().setItem(slot, new ItemStack(ModItems.DEPLETED_FUEL_ROD.get(), stack.getCount()));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int fuel = remainingFuel(stack);
        tooltip.add(Component.translatable("fissioncore.tooltip.fuel", fuel * 100 / Math.max(1, stack.getMaxDamage()))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("fissioncore.tooltip.fuel_rod", ReactorPhysics.fmt(ReactorPhysics.HEAT_PER_ROD))
                .withStyle(ChatFormatting.GRAY));
    }
}
