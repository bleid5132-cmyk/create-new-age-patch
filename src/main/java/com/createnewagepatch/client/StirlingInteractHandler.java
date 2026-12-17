package com.createnewagepatch.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.IStirlingHeatControl;
import com.createnewagepatch.StirlingHeat;
import com.createnewagepatch.StirlingInteraction;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Client side: right-click a Create: New Age Stirling Engine with an empty main hand (not sneaking) -> slider screen. */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class StirlingInteractHandler {
    private StirlingInteractHandler() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide) return;
        if (!StirlingInteraction.matches(event.getEntity(), event.getHand(), event.getLevel(), event.getPos())) return;
        BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
        int current = be instanceof IStirlingHeatControl c ? c.cnap$getTargetHeat() : StirlingHeat.MIN;
        Minecraft.getInstance().setScreen(new StirlingSliderScreen(event.getPos().immutable(), current));
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
