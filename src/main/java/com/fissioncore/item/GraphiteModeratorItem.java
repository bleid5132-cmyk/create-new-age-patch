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

/** Graphite moderator block insert: +25% reactor efficiency. */
public class GraphiteModeratorItem extends Item {
    public GraphiteModeratorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        ReactorBlockEntity reactor = ReactorItemHelper.reactorAt(ctx);
        if (reactor == null) return InteractionResult.PASS;
        if (!ctx.getLevel().isClientSide) {
            Player player = ctx.getPlayer();
            if (reactor.installGraphite()) {
                if (player == null || !player.getAbilities().instabuild) ctx.getItemInHand().shrink(1);
                if (player != null) player.displayClientMessage(Component.translatable("fissioncore.message.graphite_installed")
                        .withStyle(ChatFormatting.GREEN), true);
            } else if (player != null) {
                player.displayClientMessage(Component.translatable("fissioncore.message.graphite_present")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fissioncore.tooltip.graphite",
                ReactorPhysics.fmt((ReactorPhysics.GRAPHITE_BONUS - 1.0) * 100)).withStyle(ChatFormatting.GRAY));
    }
}
