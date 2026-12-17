package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.PylonTransformerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.antarcticgardens.cna.content.electricity.connector.ElectricalConnectorRenderer;

/**
 * Renders both Power Line Wires (via {@link HvWireRenderer}) and directly attached Create: New Age wires
 * (via {@link ElectricalConnectorRenderer}) on a {@link PylonTransformerBlockEntity}.
 */
public class PylonTransformerRenderer implements BlockEntityRenderer<PylonTransformerBlockEntity> {
    private final ElectricalConnectorRenderer cnaRenderer;

    public PylonTransformerRenderer(BlockEntityRendererProvider.Context ctx) {
        this.cnaRenderer = new ElectricalConnectorRenderer(ctx);
    }

    @Override
    public void render(PylonTransformerBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        HvWireRenderer.renderConnections(be, be, partialTick, poseStack, buffers);
        cnaRenderer.render(be, partialTick, poseStack, buffers, packedLight, packedOverlay);
    }

    @Override
    public AABB getRenderBoundingBox(PylonTransformerBlockEntity be) {
        List<BlockPos> all = new ArrayList<>(be.getConnections());
        all.addAll(be.getConnectorPositions().keySet());
        return HvWireRenderer.renderBoundingBox(be.getBlockPos(), all);
    }

    @Override
    public boolean shouldRenderOffScreen(PylonTransformerBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
