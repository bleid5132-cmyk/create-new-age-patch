package com.fissioncore.item;

import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.blockentity.ReactorBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

final class ReactorItemHelper {
    private ReactorItemHelper() {}

    static ReactorBlockEntity reactorAt(UseOnContext ctx) {
        var be = ctx.getLevel().getBlockEntity(ctx.getClickedPos());
        if (be instanceof ReactorBlockEntity r) return r;
        if (be instanceof ReactorHeatPortBlockEntity port) return port.getController();
        return null;
    }

    static void give(Player player, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!player.addItem(stack)) player.drop(stack, false);
    }
}
