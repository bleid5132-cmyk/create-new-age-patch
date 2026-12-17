package com.createnewagepatch;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Server side: swallow the empty-hand right-click on the Stirling Engine so the off-hand item is not used. */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID)
public final class StirlingServerInteractHandler {
    private StirlingServerInteractHandler() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide) return;
        if (!StirlingInteraction.matches(event.getEntity(), event.getHand(), event.getLevel(), event.getPos())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
