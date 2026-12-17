package com.createnewagepatch.pylon.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.pylon.UndergroundCableBlock;
import com.createnewagepatch.pylon.UndergroundCableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * Renders a warm golden-amber / copper-orange emissive glow and traveling pulsation wave along
 * {@link UndergroundCableBlock} conduits while FE is actively flowing. Completely off when idle.
 */
public class UndergroundCableRenderer implements BlockEntityRenderer<UndergroundCableBlockEntity> {
    private static final ResourceLocation GLOW_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/block/underground_cable_glow.png");

    public UndergroundCableRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(UndergroundCableBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!be.isEnergized()) return;
        Level level = be.getLevel();
        if (level == null) return;

        BlockState state = be.getBlockState();
        if (state.hasProperty(UndergroundCableBlock.CASING) && state.getValue(UndergroundCableBlock.CASING).isEncased()) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        float time = (level.getGameTime() + partialTick) * 0.22F;
        float spatialPhase = (pos.getX() + pos.getY() + pos.getZ()) * 0.9F;
        float wave = 0.5F + 0.5F * (float) Math.sin(time - spatialPhase);

        // Warm amber-gold base glow + traveling copper-gold pulse
        int r = 255;
        int g = (int) (148 + 68 * wave);
        int b = (int) (36 + 52 * wave);
        int a = (int) (105 + 110 * wave);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW_TEXTURE));
        Matrix4f mat = poseStack.last().pose();

        // Warm glowing bands hugging the central armored core
        drawBox(vc, mat, 4.35F / 16F, 4.35F / 16F, 4.35F / 16F, 11.65F / 16F, 11.65F / 16F, 11.65F / 16F, r, g, b, a);

        // Connected directional sleeves with slightly phase-shifted warm pulsation
        if (state.getValue(UndergroundCableBlock.NORTH)) {
            int pa = pulseAlpha(time, spatialPhase - 0.45F);
            drawBox(vc, mat, 5.15F / 16F, 5.15F / 16F, 0.0F, 10.85F / 16F, 10.85F / 16F, 4.6F / 16F, r, g, b, pa);
        }
        if (state.getValue(UndergroundCableBlock.SOUTH)) {
            int pa = pulseAlpha(time, spatialPhase + 0.45F);
            drawBox(vc, mat, 5.15F / 16F, 5.15F / 16F, 11.4F / 16F, 10.85F / 16F, 10.85F / 16F, 1.0F, r, g, b, pa);
        }
        if (state.getValue(UndergroundCableBlock.WEST)) {
            int pa = pulseAlpha(time, spatialPhase - 0.45F);
            drawBox(vc, mat, 0.0F, 5.15F / 16F, 5.15F / 16F, 4.6F / 16F, 10.85F / 16F, 10.85F / 16F, r, g, b, pa);
        }
        if (state.getValue(UndergroundCableBlock.EAST)) {
            int pa = pulseAlpha(time, spatialPhase + 0.45F);
            drawBox(vc, mat, 11.4F / 16F, 5.15F / 16F, 5.15F / 16F, 1.0F, 10.85F / 16F, 10.85F / 16F, r, g, b, pa);
        }
        if (state.getValue(UndergroundCableBlock.DOWN)) {
            int pa = pulseAlpha(time, spatialPhase - 0.45F);
            drawBox(vc, mat, 5.15F / 16F, 0.0F, 5.15F / 16F, 10.85F / 16F, 4.6F / 16F, 10.85F / 16F, r, g, b, pa);
        }
        if (state.getValue(UndergroundCableBlock.UP)) {
            int pa = pulseAlpha(time, spatialPhase + 0.45F);
            drawBox(vc, mat, 5.15F / 16F, 11.4F / 16F, 5.15F / 16F, 10.85F / 16F, 1.0F, 10.85F / 16F, r, g, b, pa);
        }
    }

    private static int pulseAlpha(float time, float phase) {
        float w = 0.5F + 0.5F * (float) Math.sin(time - phase);
        return (int) (95 + 125 * w);
    }

    private static void drawBox(VertexConsumer vc, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b, int a) {
        // -Z (north)
        quad(vc, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, r, g, b, a);
        // +Z (south)
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, a);
        // -X (west)
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, r, g, b, a);
        // +X (east)
        quad(vc, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, r, g, b, a);
        // +Y (up)
        quad(vc, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, a);
        // -Y (down)
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz,
                             int r, int g, int b, int a) {
        int light = LightTexture.FULL_BRIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
