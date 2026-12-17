package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.PylonTopBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

/** Renders HV wires originating from a pylon top via {@link HvWireRenderer}. */
public class PylonTopRenderer implements BlockEntityRenderer<PylonTopBlockEntity> {
    public PylonTopRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PylonTopBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        HvWireRenderer.renderConnections(be, be, partialTick, poseStack, buffers);
    }

    @Override
    public AABB getRenderBoundingBox(PylonTopBlockEntity be) {
        return HvWireRenderer.renderBoundingBox(be.getBlockPos(), be.getConnections());
    }

    @Override
    public boolean shouldRenderOffScreen(PylonTopBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
