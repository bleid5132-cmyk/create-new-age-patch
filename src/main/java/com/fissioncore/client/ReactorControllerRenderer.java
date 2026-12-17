package com.fissioncore.client;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.multiblock.ReactorPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Live rod/core temperature drawn on the controller's CRT (front face, follows FACING, full-bright). */
public class ReactorControllerRenderer implements BlockEntityRenderer<ReactorBlockEntity> {
    /** CRT element of the controller model: x 3.5..12.5, y 8.5..13, front at z = -0.6 px. */
    private static final float SCREEN_CENTER_Y = 10.75F / 16F - 0.5F;
    private static final float SCREEN_FRONT = 0.5F + 0.66F / 16F;
    private static final float SCREEN_WIDTH = 8.2F / 16F;

    private final Font font;

    public ReactorControllerRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    /** Rod temperature colour (˚T), same thresholds as the GUI / Create: New Age goggles. */
    public static int color(double t, double m) {
        if (t >= ReactorPhysics.ROD_CRITICAL * m) return 0xFFFF3B30;
        if (t >= ReactorPhysics.ROD_WARN * m) return 0xFFFFB000;
        if (t >= 0.65 * ReactorPhysics.ROD_MAX_HEAT * m) return 0xFFFFE04A;
        return 0xFF39FF14;
    }

    @Override
    public void render(ReactorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ReactorBlock)) return;
        Direction facing = state.getValue(ReactorBlock.FACING);
        double rod = be.getRodTemperature();
        double core = be.getCoreAverage();          // mean of the live rods, ˚T
        double m = be.multiplier();
        String line1 = "ROD " + Math.round(rod) + " T";   // live fissioncore:reactor_rod heat, 1:1 with its goggles
        String line2;
        int color2;
        long time = be.getLevel() != null ? be.getLevel().getGameTime() : 0L;
        if (be.getCoriumCount() > 0 && (time / 20) % 2 == 0) {
            line2 = "CORIUM " + be.getCoriumCount();
            color2 = (time / 5) % 2 == 0 ? 0xFFFF3B30 : 0xFFFF8A1F;
        } else if (be.isScram()) {
            line2 = "SCRAM " + Math.round(core) + " T";
            color2 = 0xFFFF3B30;
        } else if (!be.isFormed()) {
            line2 = "INVALID";
            color2 = 0xFFFF3B30;
        } else if (be.isRunning()) {
            line2 = "ON " + Math.round(core) + " T";
            color2 = 0xFF7FE3FF;
        } else {
            line2 = "STOP " + Math.round(core) + " T";
            color2 = 0xFFB0B8C0;
        }
        float w = Math.max(font.width(line1), font.width(line2));
        float scale = Math.min(1F / 96F, SCREEN_WIDTH / Math.max(1F, w));

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0.0, SCREEN_CENTER_Y, SCREEN_FRONT);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(line1, -font.width(line1) / 2F, -9F, color(rod, m), false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(line2, -font.width(line2) / 2F, 1F, color2, false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();

        renderCherenkov(be, partialTick, pose, buffers);
    }

    /** Soft Cherenkov-blue full-bright glow shells around every burning rod while the reactor generates. */
    private void renderCherenkov(ReactorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        int[] ys = be.getGlowRodYs();
        BlockPos column = be.getGlowColumn();
        if (!be.isActivelyGenerating() || ys.length == 0 || column == null || be.getLevel() == null) return;
        BlockPos origin = be.getBlockPos();
        float time = (be.getLevel().getGameTime() + partialTick) / 20F;
        float pulse = 0.5F + 0.5F * (float) Math.sin(time * 1.6F);
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        for (int y : ys) {
            float x0 = column.getX() - origin.getX(), y0 = y - origin.getY(), z0 = column.getZ() - origin.getZ();
            shell(vc, m, x0, y0, z0, 0.04F, 0x38, 0xB6, 0xFF, (int) (255 * (0.28F + 0.12F * pulse)));
            shell(vc, m, x0, y0, z0, 0.14F, 0x6C, 0xE5, 0xFF, (int) (255 * (0.10F + 0.06F * pulse)));
        }
    }

    private static void shell(VertexConsumer vc, Matrix4f m, float x, float y, float z, float grow, int r, int g, int b, int a) {
        float x0 = x - grow, y0 = y - grow, z0 = z - grow, x1 = x + 1 + grow, y1 = y + 1 + grow, z1 = z + 1 + grow;
        float[][] q = {
                {x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0}, // north
                {x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1}, // south
                {x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1}, // west
                {x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0}, // east
                {x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1}, // up
                {x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0}, // down
        };
        for (float[] f : q) {
            for (int i = 0; i < 4; i++) vc.addVertex(m, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).setColor(r, g, b, a);
            for (int i = 3; i >= 0; i--) vc.addVertex(m, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).setColor(r, g, b, a); // both sides
        }
    }

    @Override
    public AABB getRenderBoundingBox(ReactorBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 3, p.getY() - 64, p.getZ() - 3, p.getX() + 4, p.getY() + 65, p.getZ() + 4);
    }

    @Override
    public boolean shouldRenderOffScreen(ReactorBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
