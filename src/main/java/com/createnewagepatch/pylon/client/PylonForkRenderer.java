package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.PylonForkBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

/** Renders power-line wires originating from a pylon fork crossarm via {@link HvWireRenderer}. */
public class PylonForkRenderer implements BlockEntityRenderer<PylonForkBlockEntity> {
    public PylonForkRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PylonForkBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        HvWireRenderer.renderConnections(be, be, partialTick, poseStack, buffers);
    }

    @Override
    public AABB getRenderBoundingBox(PylonForkBlockEntity be) {
        return HvWireRenderer.renderBoundingBox(be.getBlockPos(), be.getConnections());
    }

    @Override
    public boolean shouldRenderOffScreen(PylonForkBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
