package com.createnewagepatch.mixin;

import com.createnewagepatch.cable.IWireHideable;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.content.electricity.connector.ElectricalConnectorRenderer;
import org.antarcticgardens.cna.content.electricity.wire.WireType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips rendering standard Create: New Age wires when either endpoint has {@code wiresHidden == true}.
 * Never touches power-line wires (hv_wire) or energy transfer.
 */
@Mixin(value = ElectricalConnectorRenderer.class, remap = false)
public abstract class ElectricalConnectorRendererMixin {
    @Inject(method = "renderConnection", at = @At("HEAD"), cancellable = true)
    private void createnewagepatch$skipHiddenWires(BlockPos pos1, BlockPos pos2, WireType wireType,
                                                   PoseStack ms, MultiBufferSource buffer, Level level, CallbackInfo ci) {
        if (level == null) return;
        if (level.getBlockEntity(pos1) instanceof IWireHideable h1 && h1.createnewagepatch$isWiresHidden()) {
            ci.cancel();
            return;
        }
        if (level.getBlockEntity(pos2) instanceof IWireHideable h2 && h2.createnewagepatch$isWiresHidden()) {
            ci.cancel();
        }
    }
}
