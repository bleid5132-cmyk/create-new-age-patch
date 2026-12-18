package com.createnewagepatch.cable;

import com.createnewagepatch.CreateNewAgePatch;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.antarcticgardens.cna.content.electricity.connector.ElectricalConnectorBlock;
import org.antarcticgardens.cna.content.electricity.wire.ElectricWireItem;

/**
 * Handles Shift+RMB on standard Create: New Age {@link ElectricalConnectorBlock} to toggle visibility
 * of connected standard Create: New Age wires without affecting power-line wires (hv_wire) or energy flow.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID)
public final class CnaWireHideHandler {
    private CnaWireHideHandler() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) return;
        if (player.getMainHandItem().getItem() instanceof ElectricWireItem) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalConnectorBlock)) return;
        if (!(level.getBlockEntity(pos) instanceof IWireHideable hideable)) return;

        if (!level.isClientSide) {
            boolean nextHidden = !hideable.createnewagepatch$isWiresHidden();
            hideable.createnewagepatch$setWiresHidden(nextHidden);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, nextHidden ? 0.85F : 1.15F);
            player.displayClientMessage(
                    Component.translatable(nextHidden
                            ? "tooltip.createnewagepatch.cna_wires_hidden"
                            : "tooltip.createnewagepatch.cna_wires_shown")
                            .withStyle(nextHidden ? ChatFormatting.YELLOW : ChatFormatting.GREEN),
                    true);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}
