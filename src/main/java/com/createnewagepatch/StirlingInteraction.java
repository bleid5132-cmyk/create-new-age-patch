package com.createnewagepatch;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

/** Shared condition: empty-main-hand, non-sneaking right-click on a Create: New Age Stirling Engine. */
public final class StirlingInteraction {
    private StirlingInteraction() {}

    public static boolean matches(Player player, InteractionHand hand, Level level, BlockPos pos) {
        if (hand != InteractionHand.MAIN_HAND) return false;
        if (player.isShiftKeyDown()) return false;
        if (!player.getMainHandItem().isEmpty()) return false;
        return StirlingHeat.STIRLING_ENGINE_ID.equals(
                BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString());
    }
}
