package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.HvConnectorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

/** Renders HV wires originating from an HV connector via {@link HvWireRenderer}. */
public class HvConnectorRenderer implements BlockEntityRenderer<HvConnectorBlockEntity> {
    public HvConnectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(HvConnectorBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        HvWireRenderer.renderConnections(be, be, partialTick, poseStack, buffers);
    }

    @Override
    public AABB getRenderBoundingBox(HvConnectorBlockEntity be) {
        return HvWireRenderer.renderBoundingBox(be.getBlockPos(), be.getConnections());
    }

    @Override
    public boolean shouldRenderOffScreen(HvConnectorBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
