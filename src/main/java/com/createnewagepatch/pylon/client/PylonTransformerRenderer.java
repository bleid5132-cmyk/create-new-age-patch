package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.PylonTransformerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

/** Renders power-line wires attached to a {@link PylonTransformerBlockEntity} via {@link HvWireRenderer}. */
public class PylonTransformerRenderer implements BlockEntityRenderer<PylonTransformerBlockEntity> {
    public PylonTransformerRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PylonTransformerBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        HvWireRenderer.renderConnections(be, be, partialTick, poseStack, buffers);
    }

    @Override
    public AABB getRenderBoundingBox(PylonTransformerBlockEntity be) {
        return HvWireRenderer.renderBoundingBox(be.getBlockPos(), be.getConnections());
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
