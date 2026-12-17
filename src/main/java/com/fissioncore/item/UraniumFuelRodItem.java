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

/** Thorium fuel rod (crafted from Create: New Age radioactive thorium). Loaded into a controller slot it fuels one Create: New Age Reactor Rod; durability = seconds of operation, spent rods become depleted rods. */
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
            switch (reactor.insertFuelRod(remainingFuel(stack))) {
                case OK -> {
                    if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
                    if (player != null) player.displayClientMessage(Component.translatable("fissioncore.message.rod_inserted",
                            reactor.getFuelRodCount(), reactor.getFuelCapacity()).withStyle(ChatFormatting.GREEN), true);
                }
                case FULL -> {
                    if (player != null) player.displayClientMessage(Component.translatable("fissioncore.message.reactor_full",
                            reactor.getFuelCapacity()).withStyle(ChatFormatting.RED), true);
                }
                case NOT_FORMED -> {
                    if (player != null) reactor.reportTo(player);
                }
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
        tooltip.add(Component.translatable("fissioncore.tooltip.fuel_rod", ReactorPhysics.fmt(ReactorPhysics.HEAT_PER_ROD_BLOCK))
                .withStyle(ChatFormatting.GRAY));
    }
}
